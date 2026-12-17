package com.levinium.photoeditor

import android.Manifest
import android.app.Application
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.levinium.photoeditor.detect.ObjectEraser
import com.levinium.photoeditor.detect.FaceDetector
import com.levinium.photoeditor.io.ImageIo
import com.levinium.photoeditor.io.LoadedImage
import com.levinium.photoeditor.io.SessionStore
import com.levinium.photoeditor.model.AdjustOp
import com.levinium.photoeditor.model.EditSteps
import com.levinium.photoeditor.model.AdjustParam
import com.levinium.photoeditor.model.Affine
import com.levinium.photoeditor.model.CropMath
import com.levinium.photoeditor.model.CropOp
import com.levinium.photoeditor.model.CropRatio
import com.levinium.photoeditor.model.DrawOp
import com.levinium.photoeditor.model.EraseOp
import com.levinium.photoeditor.model.Filter
import com.levinium.photoeditor.model.FlipOp
import com.levinium.photoeditor.model.Geometry
import com.levinium.photoeditor.model.GeometryOp
import com.levinium.photoeditor.model.History
import com.levinium.photoeditor.model.OcrLine
import com.levinium.photoeditor.model.OcrWord
import com.levinium.photoeditor.model.Op
import com.levinium.photoeditor.model.P
import com.levinium.photoeditor.model.PiiFinder
import com.levinium.photoeditor.model.PiiHit
import com.levinium.photoeditor.model.PiiKind
import com.levinium.photoeditor.model.R
import com.levinium.photoeditor.model.RegionMode
import com.levinium.photoeditor.model.RegionOp
import com.levinium.photoeditor.model.RotateOp
import com.levinium.photoeditor.model.Session
import com.levinium.photoeditor.model.ShapeKind
import com.levinium.photoeditor.model.StepOp
import com.levinium.photoeditor.model.StraightenOp
import com.levinium.photoeditor.model.StrokeOp
import com.levinium.photoeditor.model.straightenDegrees
import com.levinium.photoeditor.model.union
import com.levinium.photoeditor.ocr.TextScanResult
import com.levinium.photoeditor.ocr.TextScanner
import com.levinium.photoeditor.render.Previews
import com.levinium.photoeditor.render.Renderer
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tool {
    /** No tool picked: the photo can be zoomed and panned, and Back closes it. */
    NONE,
    CROP, FIND_TEXT, FACES, ERASE, ROTATE, ADJUST, FILTERS, SELECT, PEN, HIGHLIGHTER, RECT, ARROW, TEXT, STEP, BLUR,
}

/** Progress of reading the text in the image for the Find text tool. */
/** Eraser brush widths, in dp on screen, so a zoomed-in view paints finer in the photo. */
enum class BrushSize(val label: String, val dp: Int) { SMALL("Small", 16), MEDIUM("Medium", 32), LARGE("Large", 56) }

/** The Faces tool's search. Face areas are in straightened source pixels, like any op. */
sealed interface FaceState {
    data object Idle : FaceState
    data object Running : FaceState
    data class Done(val faces: List<R>) : FaceState
    data class Failed(val message: String) : FaceState
}

sealed interface ScanState {
    data object Idle : ScanState
    data object Running : ScanState
    data class Done(val lines: List<OcrLine>, val hits: List<PiiHit>) : ScanState
    data class Failed(val message: String) : ScanState
}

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
private const val SESSION_KEY = "session"
private const val HALF_PIXEL = 0.5f
private const val MAX_STRAIGHTEN = 45f
private const val TENTHS = 10f

/** Orientations tried when reading text: as captured, then a quarter turn either way, then upside down. */
private val SCAN_TURNS: List<List<Op>> = listOf(
    emptyList(),
    listOf(RotateOp(0, clockwise = true)),
    listOf(RotateOp(0, clockwise = false)),
    listOf(RotateOp(0, clockwise = true), RotateOp(0, clockwise = true)),
)

/** A reading this confident, with this much text, is taken as upright without trying the others. */
private const val SURE_CONFIDENCE = 80f
private const val SURE_SCORE = 20f

/** Pixelated areas reach this far past the text, as a fraction of its height. */
private const val REDACT_PAD = 0.2f
private const val FACE_SIDE_PAD = 0.15f
private const val FACE_TOP_PAD = 0.3f
private const val FACE_BOTTOM_PAD = 0.1f

/** A text being typed: new at [at] with [lin], or an edit of [editingId]. */
data class TextDraft(val at: P, val lin: List<Float>, val text: String = "", val editingId: Long? = null)

/** A short note on what undo or redo just did; [seq] differs for each one, so a repeat shows again. */
data class StepNote(val text: String, val seq: Int)

val PALETTE = listOf(
    Color.rgb(0xE5, 0x39, 0x35), Color.rgb(0xFB, 0x8C, 0x00), Color.rgb(0xFD, 0xD8, 0x35),
    Color.rgb(0x43, 0xA0, 0x47), Color.rgb(0x1E, 0x88, 0xE5), Color.rgb(0x8E, 0x24, 0xAA),
    Color.WHITE, Color.BLACK,
)

private val STROKE_FRACTIONS = floatArrayOf(0.004f, 0.008f, 0.014f)
private val TEXT_FRACTIONS = floatArrayOf(0.035f, 0.055f, 0.085f)
private const val STEP_RADIUS_FACTOR = 0.75f

class EditorViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {

    private val sessions = SessionStore(app)

    /** Names this edit's session file; kept in saved state so a restarted process finds it. */
    private val sessionId: String = state.get<String>(SESSION_KEY)
        ?: UUID.randomUUID().toString().also { state[SESSION_KEY] = it }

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

    var tool by mutableStateOf(Tool.NONE)
    var adjustParam by mutableStateOf(AdjustParam.BRIGHTNESS)

    /** Held down by the Before button: render without the colour step. */
    var compare by mutableStateOf(false)
    var filterThumbs by mutableStateOf<Map<Filter, Bitmap>>(emptyMap())
        private set
    var color by mutableStateOf(PALETTE[0])
    var widthLevel by mutableStateOf(1)
    var regionMode by mutableStateOf(RegionMode.PIXELATE)
    var shapeKind by mutableStateOf(ShapeKind.RECT)
    var shapeFilled by mutableStateOf(false)
    var textBackground by mutableStateOf(false)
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
        viewModelScope.launch(Dispatchers.IO) {
            sessions.deleteStale(sessionId) { uri -> releaseReadGrant(uri.toUri()) }
        }
    }

    // ---- Find text: read text on the device, copy it, hide personal data ----

    private val scanner = TextScanner(app)
    private var scanJob: Job? = null

    /** The image the current scan was made of. */
    private var scannedImage: LoadedImage? = null
    private var scannedStraighten: List<Op> = emptyList()

    var scan by mutableStateOf<ScanState>(ScanState.Idle)
        private set

    /** Which kinds of personal data "Pixelate found" covers. */
    var piiKinds by mutableStateOf(PiiKind.entries.toSet())

    /** Words the user tapped or dragged over. */
    var pickedWords by mutableStateOf<Set<OcrWord>>(emptySet())
        private set

    val scanWords: List<OcrWord> get() = (scan as? ScanState.Done)?.lines?.flatMap { it.words }.orEmpty()

    /** Areas of found personal data, of the chosen kinds, that are not pixelated or blurred yet. */
    val foundToHide: List<R>
        get() {
            val done = scan as? ScanState.Done ?: return emptyList()
            return uncovered(done.hits.filter { it.kind in piiKinds }.map { padded(it.rect) })
        }

    /**
     * Reads the text in the image, once per image. The recogniser reads only upright text, so
     * the image is read as captured (upright for any screenshot), and only when that finds next
     * to nothing in the other three quarter turns, keeping whichever reads the most words.
     * The user's own rotate and flip do not matter: results are in source pixels.
     */
    fun startScan() {
        val img = image ?: return
        val src = preview ?: return
        // Scans see the photo as straightened and erased, before colour and annotations.
        val straight = ops.filter { it is StraightenOp || it is EraseOp }
        if (img == scannedImage && straight == scannedStraighten && scan !is ScanState.Failed) return
        scanJob?.cancel()
        scannedImage = img
        scannedStraighten = straight
        pickedWords = emptySet()
        scan = ScanState.Running
        val scale = previewScale
        scanJob = viewModelScope.launch {
            scan = try {
                val started = SystemClock.elapsedRealtime()
                val lines = withContext(Dispatchers.Default) {
                    bestReading(src, img.bitmap.width, img.bitmap.height, scale, straight)
                }
                if (BuildConfig.LOG_RENDER_TIMES) {
                    val ms = SystemClock.elapsedRealtime() - started
                    Log.d(LOG_TAG, "text scan ${lines.sumOf { it.words.size }} words in $ms ms")
                }
                ScanState.Done(lines, PiiFinder.find(lines))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ScanState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun bestReading(
        src: Bitmap,
        width: Int,
        height: Int,
        scale: Float,
        straight: List<Op>,
    ): List<OcrLine> {
        var best: TextScanResult? = null
        for (turns in SCAN_TURNS) {
            currentCoroutineContext().ensureActive()
            val read = scanTurned(src, width, height, scale, straight + turns)
            if (BuildConfig.LOG_RENDER_TIMES) {
                Log.d(LOG_TAG, "text scan turns=${turns.size} score=${read.score} mean=${read.meanConfidence}")
            }
            if (best == null || read.score > best.score) best = read
            if (read.meanConfidence >= SURE_CONFIDENCE && read.score >= SURE_SCORE) break
        }
        return best?.lines.orEmpty()
    }

    private fun scanTurned(src: Bitmap, width: Int, height: Int, scale: Float, turns: List<Op>): TextScanResult {
        val g = Geometry(width, height, turns)
        val upright = Renderer.renderOriented(src, turns, g, scale)
        val read = scanner.scan(upright)
        val lines = read.lines
            .sortedWith(compareBy({ it.words.first().rect.t }, { it.words.first().rect.l }))
            .map { line -> OcrLine(line.words.map { w -> w.copy(rect = g.toSource(w.rect.divided(scale))) }) }
        return TextScanResult(lines, read.score, read.meanConfidence)
    }

    /** Adds [words] to the picked words, or takes them out when [on] is false. */
    fun pickWords(words: Collection<OcrWord>, on: Boolean) {
        pickedWords = if (on) pickedWords + words else pickedWords - words.toSet()
    }

    fun clearPicked() {
        pickedWords = emptySet()
    }

    fun hideFound() = hide(foundToHide)

    /** Pixelates the picked words: one area per run of neighbouring picked words on a line. */
    fun hidePicked() {
        val done = scan as? ScanState.Done ?: return
        hide(uncovered(done.lines.flatMap(::pickedRuns).map(::padded)))
        pickedWords = emptySet()
    }

    private fun pickedRuns(line: OcrLine): List<R> {
        val runs = ArrayList<R>()
        var run: R? = null
        for (w in line.words) {
            if (w in pickedWords) {
                run = run?.let { union(it, w.rect) } ?: w.rect
            } else {
                run?.let(runs::add)
                run = null
            }
        }
        run?.let(runs::add)
        return runs
    }

    // A solid box by default: pixelated or blurred text can be partly recovered by software.
    private fun hide(areas: List<R>, mode: RegionMode = RegionMode.BOX, what: String = "area") {
        if (areas.isEmpty()) return
        commit(ops + areas.map { RegionOp(newId(), it, mode) })
        message = if (areas.size == 1) "Hid 1 $what" else "Hid ${areas.size} ${what}s"
    }

    // ---- Faces: find faces on the device and blur them ----

    private val faceDetector = FaceDetector(app)
    private var faceJob: Job? = null
    private var faceKey: Any? = null

    var faces by mutableStateOf<FaceState>(FaceState.Idle)
        private set

    /** How Hide faces covers them. */
    var faceMode by mutableStateOf(RegionMode.BLUR)

    /** Faces the user tapped to leave alone. */
    var skippedFaces by mutableStateOf<Set<R>>(emptySet())
        private set

    val foundFaces: List<R> get() = (faces as? FaceState.Done)?.faces.orEmpty()

    /** The areas Hide faces would cover: found, not skipped, not covered already. */
    val facesToHide: List<R> get() = uncovered(foundFaces.filterNot { it in skippedFaces }.map(::faceArea))

    /**
     * Looks for faces once per image and angle. Photos are upright as captured, so the other
     * quarter turns are tried only when none is found that way.
     */
    fun startFaceScan() {
        val img = image ?: return
        val src = preview ?: return
        // Scans see the photo as straightened and erased, before colour and annotations.
        val straight = ops.filter { it is StraightenOp || it is EraseOp }
        val key = img to straight
        if (key == faceKey && faces !is FaceState.Failed) return
        faceJob?.cancel()
        faceKey = key
        skippedFaces = emptySet()
        faces = FaceState.Running
        val scale = previewScale
        faceJob = viewModelScope.launch {
            faces = try {
                val started = SystemClock.elapsedRealtime()
                val found = withContext(Dispatchers.Default) {
                    findFaces(src, img.bitmap.width, img.bitmap.height, scale, straight)
                }
                if (BuildConfig.LOG_RENDER_TIMES) {
                    Log.d(LOG_TAG, "faces ${found.size} in ${SystemClock.elapsedRealtime() - started} ms")
                }
                FaceState.Done(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FaceState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun findFaces(src: Bitmap, width: Int, height: Int, scale: Float, straight: List<Op>): List<R> {
        val ctx = currentCoroutineContext()
        for (turns in SCAN_TURNS) {
            ctx.ensureActive()
            val g = Geometry(width, height, straight + turns)
            val pic = Renderer.renderOriented(src, straight + turns, g, scale)
            val found = faceDetector.detect(pic) { ctx.ensureActive() }
            pic.recycle()
            if (found.isNotEmpty()) return found.map { g.toSource(it.rect.divided(scale)) }
        }
        return emptyList()
    }

    /** Leaves a face alone, or takes it back. */
    fun toggleFace(face: R) {
        skippedFaces = if (face in skippedFaces) skippedFaces - face else skippedFaces + face
    }

    fun hideFaces() = hide(facesToHide, faceMode, "face")

    /** A face box reaches from brows to chin: widen it, and more upwards for the hair. */
    fun faceArea(face: R): R = R(
        face.l - face.width * FACE_SIDE_PAD, face.t - face.height * FACE_TOP_PAD,
        face.r + face.width * FACE_SIDE_PAD, face.b + face.height * FACE_BOTTOM_PAD,
    )

    // ---- Erase: remove an object and fill the area in from around it ----

    private val eraser = ObjectEraser(app)

    var brush by mutableStateOf(BrushSize.MEDIUM)

    /** The stroke being erased, shown until the result is in. */
    var pendingErase by mutableStateOf<StrokeOp?>(null)
        private set

    /** Erases what [stroke] (straightened source pixels) covers and fills it in from around it. */
    fun erase(stroke: StrokeOp) {
        val img = image ?: return
        if (pendingErase != null) return
        val base = ops
        val src = img.bitmap
        // Erases live in source pixels before straightening, like the photo itself.
        val unturn = Affine.straighten(src.width.toFloat(), src.height.toFloat(), base.straightenDegrees()).inverse()
        val points = stroke.points.map(unturn::map)
        val width = stroke.width * unturn.scale
        pendingErase = stroke
        viewModelScope.launch {
            try {
                val started = SystemClock.elapsedRealtime()
                val op = withContext(Dispatchers.Default) { eraser.patch(src, base, points, width) }
                if (BuildConfig.LOG_RENDER_TIMES) {
                    Log.d(LOG_TAG, "erase in ${SystemClock.elapsedRealtime() - started} ms")
                }
                if (op != null && image == img) commit(ops + op.copy(id = newId()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Could not erase: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                pendingErase = null
            }
        }
    }

    override fun onCleared() {
        faceDetector.close()
        eraser.close()
        super.onCleared()
    }

    private fun padded(r: R): R = r.inflate(min(r.width, r.height) * REDACT_PAD)

    private fun uncovered(areas: List<R>): List<R> = areas.filterNot(::isHidden)

    /** True when a redaction area already covers all of [area]. */
    fun isHidden(area: R): Boolean = ops.any { op ->
        op is RegionOp && op.rect.let { c -> c.l <= area.l && c.t <= area.t && c.r >= area.r && c.b >= area.b }
    }

    /** Copies the picked words, or all the text when none are picked, line by line. */
    fun copyText() {
        val done = scan as? ScanState.Done ?: return
        val text = done.lines
            .map { line -> line.words.filter { pickedWords.isEmpty() || it in pickedWords } }
            .filter { it.isNotEmpty() }
            .joinToString("\n") { words -> words.joinToString(" ") { it.text } }
        if (text.isEmpty()) return
        val clipboard = getApplication<Application>().getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Text from image", text))
        // Android 13 and later show their own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) message = "Copied"
    }

    // ---- session: survives Android ending the process while the editor is in the background ----

    /** Reloads the image and the edit history if this editor was ended in the background. */
    fun restoreSession(): Boolean {
        val session = sessions.read(sessionId) ?: return false
        load(session.uri.toUri(), session)
        return true
    }

    /** Called whenever the editor leaves the screen. */
    fun persistSession() {
        val uri = sourceUri ?: return
        if (image == null) return
        val session = Session.of(uri.toString(), nextId, tool.name, history, savedOps, cropRatio.name)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { sessions.write(sessionId, session) }
                .onFailure { Log.w(LOG_TAG, "Could not keep the edit session", it) }
        }
    }

    /** Called when the user leaves the editor for good. */
    fun endSession() {
        sourceUri?.let(::releaseReadGrant)
        viewModelScope.launch(Dispatchers.IO) { sessions.delete(sessionId) }
    }

    /** Keeps read access to a photo-picker image, so a restarted process can open it again. */
    fun keepReadGrant(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver
                .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun releaseReadGrant(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        if (resolver.persistedUriPermissions.any { it.uri == uri }) {
            runCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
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
                    // A photo closed or replaced while this rendered must not show it.
                    if (image === img) rendered = result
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
            snapshotFlow {
                Triple(image, tool == Tool.FILTERS, ops.filter { it is GeometryOp || it is CropOp || it is EraseOp })
            }
                .distinctUntilChanged()
                .collectLatest { (img, visible, frameOps) ->
                    if (img == null || !visible) return@collectLatest
                    filterThumbs = withContext(Dispatchers.Default) {
                        Previews.filterThumbs(img.bitmap, frameOps, THUMB_MAX_SIDE)
                    }
                }
        }
    }

    /** Starts the edit afresh, or where [restore] left it: history, tool, scans and selection. */
    private fun resetEdit(restore: Session?) {
        scanJob?.cancel()
        scan = ScanState.Idle
        faceJob?.cancel()
        faces = FaceState.Idle
        faceKey = null
        skippedFaces = emptySet()
        scannedImage = null
        pickedWords = emptySet()
        history = restore?.history ?: History()
        ops = history.current
        savedOps = restore?.savedOps ?: ops
        liveOps = null
        selectedId = null
        textDraft = null
        stepNote = null
        nextId = restore?.nextId ?: nextId
        tool = Tool.entries.firstOrNull { it.name == restore?.tool } ?: Tool.NONE
        cropRatio = CropRatio.entries.firstOrNull { it.name == restore?.cropRatio } ?: CropRatio.FREE
        refreshFlags()
    }

    fun load(uri: Uri, restore: Session? = null) {
        if (sourceUri == uri && image != null) return
        sourceUri = uri
        viewModelScope.launch {
            busy = true
            try {
                val loaded = withContext(Dispatchers.IO) { ImageIo.load(getApplication(), uri) }
                val (prev, drf) = withContext(Dispatchers.Default) {
                    Previews.shrink(loaded.bitmap, PREVIEW_MAX_SIDE) to Previews.shrink(loaded.bitmap, DRAFT_MAX_SIDE)
                }
                // Closed, or another photo opened, while this one was loading.
                if (sourceUri != uri) return@launch
                prev.let { (b, s) -> preview = b; previewScale = s }
                drf.let { (b, s) -> draft = b; draftScale = s }
                image = loaded
                resetEdit(restore)
            } catch (e: Exception) {
                if (sourceUri == uri) loadError = e.message ?: e.javaClass.simpleName
            } finally {
                // A newer load owns the flag; close() clears it for a load it abandoned.
                if (sourceUri == uri) busy = false
            }
        }
    }

    fun newId() = nextId++

    private val shortSide get() = image?.let { min(it.bitmap.width, it.bitmap.height) } ?: 1000
    val strokeWidth get() = max(2f, shortSide * STROKE_FRACTIONS[widthLevel])
    val textSize get() = max(12f, shortSide * TEXT_FRACTIONS[widthLevel])
    val stepRadius get() = textSize * STEP_RADIUS_FACTOR

    /** What the width setting is called for the current tool. */
    val sizeLabel get() = if (tool == Tool.TEXT || tool == Tool.STEP) "Size" else "Width"

    /** The number the next step marker gets: one more than the highest so far. */
    val nextStep get() = (ops.filterIsInstance<StepOp>().maxOfOrNull { it.number } ?: 0) + 1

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

    /** What the last undo or redo did, shown briefly over the photo; [StepNote.seq] tells repeats apart. */
    var stepNote by mutableStateOf<StepNote?>(null)
        private set

    fun undo() {
        if (!history.canUndo) return
        val label = EditSteps.describe(history.states[history.index - 1], history.current)
        ops = history.undo()
        afterStep("Undo: $label")
    }

    fun redo() {
        if (!history.canRedo) return
        ops = history.redo()
        afterStep("Redo: " + EditSteps.describe(history.states[history.index - 1], history.current))
    }

    /** Every step so far, oldest first, and how many of them are applied now. */
    fun historySteps(): Pair<List<String>, Int> = EditSteps.describeAll(history.states) to history.index

    /** Undoes or redoes as many steps as it takes to reach the state after [applied] steps. */
    fun jumpTo(applied: Int) {
        if (applied == history.index) return
        ops = history.jumpTo(applied)
        afterStep(if (applied == 0) "Back to the original" else "${history.index} of ${history.states.lastIndex} steps")
    }

    private fun afterStep(note: String) {
        liveOps = null
        selectedId = selectedId?.takeIf { id -> ops.any { it.id == id } }
        stepNote = StepNote(note, (stepNote?.seq ?: 0) + 1)
        refreshFlags()
    }

    /**
     * Leaves the photo for the gallery: forgets the edit and its session. Unsaved changes are
     * lost, so the screen asks first.
     */
    fun close() {
        endSession()
        image = null
        sourceUri = null
        busy = false
        loadError = null
        rendered = null
        preview = null
        draft = null
        resetEdit(null)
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

    // ---- straighten ----

    private var straightenId: Long? = null

    /** -1 when the orientation mirrors the image, so the slider still turns it clockwise. */
    private val turnSign get() = if (rendered?.geometry?.mirrored == true) -1f else 1f

    /** The straighten angle on show, as the slider shows it (clockwise on screen). */
    val straightenDegrees get() = shownOps.straightenDegrees() * turnSign

    /**
     * [base] with the photo turned to [shown] degrees (clockwise on screen). Annotations move with
     * the photo; the crop frame stays where it is.
     */
    private fun straightenedOps(base: List<Op>, shown: Float): List<Op> {
        val img = image ?: return base
        val w = img.bitmap.width.toFloat()
        val h = img.bitmap.height.toFloat()
        val deg = ((shown * turnSign).coerceIn(-MAX_STRAIGHTEN, MAX_STRAIGHTEN) * TENTHS).roundToInt() / TENTHS
        val old = base.straightenDegrees()
        if (deg == old) return base
        val t = Affine.straighten(w, h, old).inverse().then(Affine.straighten(w, h, deg))
        val rest = base.mapNotNull { op ->
            when (op) {
                is StraightenOp -> null
                is DrawOp -> op.mapped(t)
                else -> op
            }
        }
        if (deg == 0f) return rest
        val id = base.filterIsInstance<StraightenOp>().firstOrNull()?.id
            ?: straightenId ?: newId().also { straightenId = it }
        return listOf(StraightenOp(id, deg)) + rest
    }

    fun previewStraighten(shown: Float) = setLive(straightenedOps(ops, shown))

    fun commitStraighten() {
        liveOps?.let { commit(it) }
        straightenId = null
    }

    fun setStraighten(shown: Float) = commit(straightenedOps(ops, shown))

    /** The crop shape the frame keeps while dragging; [CropRatio.FREE] keeps none. */
    var cropRatio by mutableStateOf(CropRatio.FREE)

    /** Width / height the frame [frame] (oriented pixels) must keep, or null when free. */
    fun lockedRatio(g: Geometry, frame: R): Float? =
        cropRatio.value(frame.height > frame.width, g.width.toFloat(), g.height.toFloat())

    /**
     * Locks [ratio] and fits the frame to it: as large as the image allows, centred where the
     * frame was, the same way round as the frame unless [turn] asks for the other way.
     */
    fun applyCropRatio(ratio: CropRatio, turn: Boolean = false) {
        cropRatio = ratio
        val g = rendered?.geometry ?: return
        val current = g.orientedCrop(ops)
        val bounds = R(0f, 0f, g.width.toFloat(), g.height.toFloat())
        val value = ratio.value((current.height > current.width) != turn, bounds.r, bounds.b) ?: return
        val frame = CropMath.fitRatio(current, bounds, value)
        val full = frame.width >= bounds.width - HALF_PIXEL && frame.height >= bounds.height - HALF_PIXEL
        setCrop(if (full) null else g.toSource(frame))
    }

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

    /** Saves a copy; [then] runs once it is written (not when a permission must be asked first). */
    fun saveCopy(then: (() -> Unit)? = null) {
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
            then?.invoke()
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
