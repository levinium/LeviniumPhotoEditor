package com.levinium.photoeditor.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import com.levinium.photoeditor.model.OcrLine
import com.levinium.photoeditor.model.OcrWord
import com.levinium.photoeditor.model.R
import java.io.File

private const val LANGUAGE = "eng"
private const val MIN_CONFIDENCE = 40f
private const val PERCENT = 100f

/**
 * Lines read from one image. [score] is the confident letters and digits read, which is far
 * higher for upright text than for the same text turned, so it picks the orientation.
 */
class TextScanResult(val lines: List<OcrLine>, val score: Float, val meanConfidence: Float)

/**
 * Reads text on the device with Tesseract. The English model ships in the APK's assets and is
 * copied to app storage on first use, because Tesseract reads its model from a file path.
 */
class TextScanner(private val context: Context) {

    private val root = File(context.noBackupFilesDir, "ocr")

    private fun ensureModel() {
        val name = "$LANGUAGE.traineddata"
        val target = File(root, "tessdata/$name")
        val size = context.assets.openFd("tessdata/$name").use { it.length }
        if (target.isFile && target.length() == size) return
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "$name.tmp")
        context.assets.open("tessdata/$name").use { input -> tmp.outputStream().use { input.copyTo(it) } }
        tmp.renameTo(target)
    }

    /**
     * Words in [bitmap], grouped into lines, with rectangles in [bitmap] pixels. Words the
     * recogniser is unsure of are dropped. Blocking: call off the main thread.
     */
    fun scan(bitmap: Bitmap): TextScanResult {
        ensureModel()
        val api = TessBaseAPI()
        try {
            check(api.init(root.absolutePath, LANGUAGE)) { "Could not start text recognition" }
            // Screens are mostly short pieces of text scattered around, not paragraphs.
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
            api.setImage(bitmap)
            api.getUTF8Text()
            return readLines(api)
        } finally {
            api.recycle()
        }
    }

    private fun readLines(api: TessBaseAPI): TextScanResult {
        val lines = ArrayList<OcrLine>()
        var words = ArrayList<OcrWord>()
        var score = 0f
        var confSum = 0f
        var count = 0
        val it = api.resultIterator ?: return TextScanResult(lines, 0f, 0f)
        try {
            it.begin()
            val word = TessBaseAPI.PageIteratorLevel.RIL_WORD
            val line = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
            do {
                if (it.isAtBeginningOf(line) && words.isNotEmpty()) {
                    lines.add(OcrLine(words))
                    words = ArrayList()
                }
                val text = it.getUTF8Text(word)?.trim().orEmpty()
                val conf = it.confidence(word)
                if (text.isNotEmpty() && conf >= MIN_CONFIDENCE) {
                    score += text.count(Char::isLetterOrDigit) * conf / PERCENT
                    confSum += conf
                    count++
                    val b = it.getBoundingRect(word)
                    val rect = R(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
                    words.add(OcrWord(text, rect))
                }
            } while (it.next(word))
            if (words.isNotEmpty()) lines.add(OcrLine(words))
        } finally {
            it.delete()
        }
        return TextScanResult(lines, score, if (count == 0) 0f else confSum / count)
    }
}
