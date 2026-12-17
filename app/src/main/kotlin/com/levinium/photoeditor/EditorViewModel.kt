package com.levinium.photoeditor

import android.Manifest
import android.app.Application
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.levinium.photoeditor.io.ImageIo
import com.levinium.photoeditor.io.LoadedImage
import com.levinium.photoeditor.model.CropOp
import com.levinium.photoeditor.model.FlipOp
import com.levinium.photoeditor.model.Geometry
import com.levinium.photoeditor.model.GeometryOp
import com.levinium.photoeditor.model.History
import com.levinium.photoeditor.model.Op
import com.levinium.photoeditor.model.P
import com.levinium.photoeditor.model.R
import com.levinium.photoeditor.model.RegionMode
import com.levinium.photoeditor.model.RotateOp
import com.levinium.photoeditor.render.Renderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

enum class Tool { CROP, ROTATE, SELECT, PEN, HIGHLIGHTER, RECT, ARROW, TEXT, BLUR }

/** The oriented, annotated image the canvas shows, with the geometry it was rendered for. */
class Rendered(val bitmap: Bitmap, val geometry: Geometry)

/** A text being typed: new at [at] with [lin], or an edit of [editingId]. */
data class TextDraft(val at: P, val lin: List<Float>, val text: String = "", val editingId: Long? = null)

val PALETTE = listOf(
    Color.rgb(0xE5, 0x39, 0x35), Color.rgb(0xFB, 0x8C, 0x00), Color.rgb(0xFD, 0xD8, 0x35),
    Color.rgb(0x43, 0xA0, 0x47), Color.rgb(0x1E, 0x88, 0xE5), Color.rgb(0x8E, 0x24, 0xAA),
    Color.WHITE, Color.BLACK,
)

private val STROKE_FRACTIONS = floatArrayOf(0.004f, 0.008f, 0.014f)
private val TEXT_FRACTIONS = floatArrayOf(0.035f, 0.055f, 0.085f)

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    var image by mutableStateOf<LoadedImage?>(null)
        private set
    var sourceUri by mutableStateOf<Uri?>(null)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set

    private var history = History()
    private var nextId = 1L
    private var savedOps: List<Op> = emptyList()

    /** Committed document. */
    var ops by mutableStateOf<List<Op>>(emptyList())
        private set

    /** Uncommitted state during a gesture; shown instead of [ops] until committed. */
    var liveOps by mutableStateOf<List<Op>?>(null)
        private set
    val shownOps get() = liveOps ?: ops

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var rendered by mutableStateOf<Rendered?>(null)
        private set

    var tool by mutableStateOf(Tool.CROP)
    var color by mutableStateOf(PALETTE[0])
    var widthLevel by mutableStateOf(1)
    var regionMode by mutableStateOf(RegionMode.PIXELATE)
    var selectedId by mutableStateOf<Long?>(null)
    var textDraft by mutableStateOf<TextDraft?>(null)

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var shareIntent by mutableStateOf<Intent?>(null)
    var writeRequest by mutableStateOf<IntentSender?>(null)
    var needsStoragePermission by mutableStateOf(false)

    val isDirty get() = ops != savedOps

    init {
        startRendering()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startRendering() {
        viewModelScope.launch {
            // Crop changes never re-render: the canvas frames the crop over the full image.
            snapshotFlow { image to shownOps.filterNot { it is CropOp } }
                .distinctUntilChanged()
                .collectLatest { (img, drawOps) ->
                    if (img == null) return@collectLatest
                    val result = withContext(Dispatchers.Default) {
                        val g = Geometry(img.bitmap.width, img.bitmap.height, drawOps)
                        Rendered(Renderer.renderOriented(img.bitmap, drawOps, g), g)
                    }
                    rendered = result
                }
        }
    }

    fun load(uri: Uri) {
        if (sourceUri == uri && image != null) return
        sourceUri = uri
        viewModelScope.launch {
            busy = true
            try {
                image = withContext(Dispatchers.IO) { ImageIo.load(getApplication(), uri) }
                history = History()
                ops = emptyList()
                savedOps = emptyList()
                refreshFlags()
            } catch (e: Exception) {
                loadError = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun newId() = nextId++

    private val shortSide get() = image?.let { min(it.bitmap.width, it.bitmap.height) } ?: 1000
    val strokeWidth get() = max(2f, shortSide * STROKE_FRACTIONS[widthLevel])
    val textSize get() = max(12f, shortSide * TEXT_FRACTIONS[widthLevel])

    // ---- edits ----

    fun commit(next: List<Op>) {
        history.push(next)
        ops = history.current
        liveOps = null
        if (selectedId != null && ops.none { it.id == selectedId }) selectedId = null
        refreshFlags()
    }

    fun setLive(next: List<Op>?) {
        liveOps = next
    }

    fun undo() {
        ops = history.undo()
        liveOps = null
        selectedId = selectedId?.takeIf { id -> ops.any { it.id == id } }
        refreshFlags()
    }

    fun redo() {
        ops = history.redo()
        liveOps = null
        refreshFlags()
    }

    private fun refreshFlags() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun add(op: Op) = commit(ops + op)

    fun replace(op: Op) = commit(ops.map { if (it.id == op.id) op else it })

    fun withReplaced(base: List<Op>, op: Op) = base.map { if (it.id == op.id) op else it }

    fun delete(id: Long) {
        commit(ops.filterNot { it.id == id })
        selectedId = null
    }

    fun rotate(clockwise: Boolean) = add(RotateOp(newId(), clockwise))
    fun flip(horizontal: Boolean) = add(FlipOp(newId(), horizontal))
    fun resetOrientation() = commit(ops.filterNot { it is GeometryOp })

    /** The single crop op is replaced in place, so re-editing never stacks crops. */
    fun cropOpsWith(base: List<Op>, rect: R?): List<Op> {
        val existing = base.firstOrNull { it is CropOp }
        return when {
            rect == null -> base.filterNot { it is CropOp }
            existing != null -> base.map { if (it is CropOp) CropOp(it.id, rect) else it }
            else -> base + CropOp(newId(), rect)
        }
    }

    fun setCrop(rect: R?) = commit(cropOpsWith(ops, rect))

    // ---- output ----

    private suspend fun exportBitmap(): Bitmap? {
        val img = image ?: return null
        val snapshot = ops
        return withContext(Dispatchers.Default) { Renderer.export(img.bitmap, snapshot) }
    }

    fun saveCopy() {
        val img = image ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            needsStoragePermission = true
            return
        }
        runOutput {
            val bmp = exportBitmap() ?: return@runOutput
            withContext(Dispatchers.IO) { ImageIo.saveCopy(getApplication(), bmp, img.displayName, img.mime) }
            savedOps = ops
            message = "Saved a copy to Pictures/Edited"
        }
    }

    fun overwrite() {
        val img = image ?: return
        val uri = sourceUri ?: return
        runOutput {
            val bmp = exportBitmap() ?: return@runOutput
            try {
                withContext(Dispatchers.IO) { ImageIo.overwrite(getApplication(), uri, bmp, img.mime) }
                savedOps = ops
                message = "Original overwritten"
            } catch (e: SecurityException) {
                val sender = writeAccessRequest(uri, e)
                if (sender != null) {
                    writeRequest = sender
                } else {
                    message = "This app was not given write access to the original. Use Save as copy."
                }
            }
        }
    }

    private fun writeAccessRequest(uri: Uri, e: SecurityException): IntentSender? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.authority == MediaStore.AUTHORITY ->
            runCatching {
                MediaStore.createWriteRequest(getApplication<Application>().contentResolver, listOf(uri)).intentSender
            }.getOrNull()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException ->
            e.userAction.actionIntent.intentSender
        else -> null
    }

    fun share() {
        val img = image ?: return
        runOutput {
            val bmp = exportBitmap() ?: return@runOutput
            shareIntent = withContext(Dispatchers.IO) {
                ImageIo.shareIntent(getApplication(), bmp, img.displayName, img.mime)
            }
        }
    }

    private fun runOutput(block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
            } catch (e: Exception) {
                message = "Failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }
}
