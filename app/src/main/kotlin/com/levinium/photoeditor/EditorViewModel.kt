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
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.levinium.photoeditor.io.ImageIo
import com.levinium.photoeditor.io.LoadedImage
import com.levinium.photoeditor.model.AdjustOp
import com.levinium.photoeditor.model.AdjustParam
import com.levinium.photoeditor.model.CropOp
import com.levinium.photoeditor.model.Filter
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Tool { CROP, ROTATE, ADJUST, FILTERS, SELECT, PEN, HIGHLIGHTER, RECT, ARROW, TEXT, BLUR }

/**
 * The oriented, annotated image the canvas shows, with the geometry it was rendered for.
 * [bitmap] is the oriented image scaled by [scale] (the preview proxy's scale).
 */
class Rendered(val bitmap: Bitmap, val geometry: Geometry, val scale: Float)

/** The longest side of the preview proxy; screens are at most this tall, so more is wasted work. */
private const val PREVIEW_MAX_SIDE = 2560
private const val DRAFT_MAX_SIDE = 1280
private const val THUMB_MAX_SIDE = 240
private const val LOG_TAG = "LeviniumRender"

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

    /** Screen-sized copy of the source the editor renders from; the full image is used on save. */
    private var preview: Bitmap? = null
    private var previewScale = 1f

    /** A smaller copy used while a finger is moving a slider or an annotation; sharpens on release. */
    private var draft: Bitmap? = null
    private var draftScale = 1f

    var tool by mutableStateOf(Tool.CROP)
    var adjustParam by mutableStateOf(AdjustParam.BRIGHTNESS)

    /** Held down by the Before button: render without the colour step. */
    var compare by mutableStateOf(false)
    var filterThumbs by mutableStateOf<Map<Filter, Bitmap>>(emptyMap())
        private set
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
        startThumbnails()
    }

    private fun startRendering() {
        viewModelScope.launch {
            // Conflate, not collectLatest: a render in progress finishes and the newest state is
            // rendered next, so a moving slider shows steady updates instead of none until release.
            snapshotFlow { renderKey() }
                .distinctUntilChanged()
                .conflate()
                .collect { key ->
                    val img = image ?: return@collect
                    val src = (if (key.interactive) draft else preview) ?: return@collect
                    val scale = if (key.interactive) draftScale else previewScale
                    val started = SystemClock.elapsedRealtime()
                    val result = withContext(Dispatchers.Default) {
                        val g = Geometry(img.bitmap.width, img.bitmap.height, key.ops)
                        val area = g.orientedCrop(key.ops)
                        val bmp = Renderer.renderOriented(src, key.ops, g, scale, area) { ensureActive() }
                        Rendered(bmp, g, scale)
                    }
                    if (BuildConfig.LOG_RENDER_TIMES) {
                        val bmp = result.bitmap
                        val ms = SystemClock.elapsedRealtime() - started
                        Log.d(LOG_TAG, "render ${bmp.width}x${bmp.height} in $ms ms")
                    }
                    rendered = result
                }
        }
    }

    private data class RenderKey(val image: LoadedImage?, val ops: List<Op>, val interactive: Boolean)

    /**
     * What the canvas render depends on. A crop drag never re-renders, because the canvas frames
     * the crop over the full image, unless a vignette has to follow the crop.
     */
    private fun renderKey(): RenderKey {
        var ops = shownOps
        if (compare) ops = ops.filterNot { it is AdjustOp }
        val adjust = ops.lastOrNull { it is AdjustOp } as AdjustOp?
        val vignette = adjust?.let { it.effective()[AdjustParam.VIGNETTE] != 0f } ?: false
        if (!vignette) ops = ops.filterNot { it is CropOp }
        return RenderKey(image, ops, liveOps != null)
    }

    /** Small renders of every filter for the Filters tool, redone when the image turns or crops. */
    private fun startThumbnails() {
        viewModelScope.launch {
            snapshotFlow { Triple(image, tool == Tool.FILTERS, ops.filter { it is GeometryOp || it is CropOp }) }
                .distinctUntilChanged()
                .collectLatest { (img, visible, frameOps) ->
                    if (img == null || !visible) return@collectLatest
                    val src = img.bitmap
                    val thumbs = withContext(Dispatchers.Default) {
                        val s = min(1f, THUMB_MAX_SIDE.toFloat() / max(src.width, src.height))
                        val tiny = src.scale(
                            max(1, (src.width * s).roundToInt()),
                            max(1, (src.height * s).roundToInt()),
                        )
                        val g = Geometry(src.width, src.height, frameOps)
                        val c = g.orientedCrop(frameOps)
                        Filter.entries.associateWith { f ->
                            val full = Renderer.renderOriented(tiny, frameOps + AdjustOp(0, f), g, s, c)
                            val l = (c.l * s).roundToInt().coerceIn(0, full.width - 1)
                            val t = (c.t * s).roundToInt().coerceIn(0, full.height - 1)
                            val w = (c.width * s).roundToInt().coerceIn(1, full.width - l)
                            val h = (c.height * s).roundToInt().coerceIn(1, full.height - t)
                            Bitmap.createBitmap(full, l, t, w, h)
                        }
                    }
                    filterThumbs = thumbs
                }
        }
    }

    fun load(uri: Uri) {
        if (sourceUri == uri && image != null) return
        sourceUri = uri
        viewModelScope.launch {
            busy = true
            try {
                val loaded = withContext(Dispatchers.IO) { ImageIo.load(getApplication(), uri) }
                withContext(Dispatchers.Default) {
                    makePreview(loaded.bitmap, PREVIEW_MAX_SIDE).let { (b, s) -> preview = b; previewScale = s }
                    makePreview(loaded.bitmap, DRAFT_MAX_SIDE).let { (b, s) -> draft = b; draftScale = s }
                }
                image = loaded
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

    private fun makePreview(full: Bitmap, maxSide: Int): Pair<Bitmap, Float> {
        val longest = max(full.width, full.height)
        if (longest <= maxSide) return full to 1f
        val s = maxSide.toFloat() / longest
        val w = max(1, (full.width * s).roundToInt())
        val h = max(1, (full.height * s).roundToInt())
        // Use the proxy's real scale, which rounding makes slightly different from s.
        return full.scale(w, h) to w.toFloat() / full.width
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

    // ---- colour ----

    /** The colour step in effect, as shown (live while a slider moves). */
    val adjustOp: AdjustOp get() = shownOps.lastOrNull { it is AdjustOp } as AdjustOp? ?: AdjustOp(0)

    /** [base] with its single colour step replaced by [op], or removed when [op] changes nothing. */
    private fun adjustOpsWith(base: List<Op>, op: AdjustOp): List<Op> {
        val existing = base.lastOrNull { it is AdjustOp } as AdjustOp?
        return when {
            op.isIdentity && op.filter == Filter.NONE -> base.filterNot { it is AdjustOp }
            existing != null -> base.map { if (it is AdjustOp) op.copy(id = existing.id) else it }
            else -> base + op.copy(id = newId())
        }
    }

    /** Shows [op] without adding an undo step; [commitColor] adds it when the slider is let go. */
    fun previewColor(op: AdjustOp) = setLive(adjustOpsWith(ops, op))

    fun commitColor() {
        liveOps?.let { commit(it) }
    }

    fun setColor(op: AdjustOp) = commit(adjustOpsWith(ops, op))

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
