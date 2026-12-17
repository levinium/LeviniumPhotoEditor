package com.levinium.photoeditor.model

/** One word read from the image; [rect] is in source-bitmap pixels. */
data class OcrWord(val text: String, val rect: R)

/** A line of words, left to right, as the recogniser grouped them. */
data class OcrLine(val words: List<OcrWord>) {
    val text: String get() = words.joinToString(" ") { it.text }
}

/** Kinds of personal data the Find text tool proposes to hide. */
enum class PiiKind(val label: String) {
    EMAIL("Emails"),
    PHONE("Phone numbers"),
    CARD("Card numbers"),
    NUMBER("ID and account numbers"),
}

/** One piece of personal data, and the words it covers on its line. */
data class PiiHit(val kind: PiiKind, val text: String, val words: List<OcrWord>) {
    val rect: R get() = words.map { it.rect }.reduce(::union)
}

fun union(a: R, b: R) = R(minOf(a.l, b.l), minOf(a.t, b.t), maxOf(a.r, b.r), maxOf(a.b, b.b))

private const val MIN_CARD_DIGITS = 13
private const val MAX_CARD_DIGITS = 19
private const val MIN_PHONE_DIGITS = 7
private const val MIN_BARE_PHONE_DIGITS = 10
private const val MAX_PHONE_DIGITS = 15
private const val LUHN_DOUBLE_LIMIT = 9
private const val LUHN_MODULUS = 10

/**
 * Finds emails, phone numbers, card numbers and ID or account numbers in recognised text.
 * Each line is searched on its own, and a match marks every word it touches, so the whole
 * word is hidden even when the recogniser joined it to a label ("Email:me@x.org").
 */
object PiiFinder {

    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")
    private val card = Regex("""(?<![\d])\d(?:[ -]?\d){12,18}(?![\d])""")
    private val iban = Regex("""\b[A-Z]{2}\d{2}(?: ?[A-Z0-9]{4}){2,7}(?: ?[A-Z0-9]{1,3})?\b""")
    private val ssn = Regex("""(?<![\d])\d{3}-\d{2}-\d{4}(?![\d])""")
    private val phone = Regex(
        """(?<![\w+])(?:\+\d{1,3}[ .-]?)?(?:\(\d{1,4}\)[ .-]?)?\d{2,11}(?:[ .-]\d{2,5}){0,4}(?![\w])""",
    )
    private val longNumber = Regex("""(?<![\d.,])\d{8,}(?![\d.,])""")
    private val date = Regex("""^\d{4}[-/.]\d{1,2}[-/.]\d{1,2}$|^\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}$""")

    fun find(lines: List<OcrLine>): List<PiiHit> = lines.flatMap(::findInLine)

    private fun findInLine(line: OcrLine): List<PiiHit> {
        val text = line.text
        // Character span of each word in [text].
        val spans = ArrayList<IntRange>(line.words.size)
        var pos = 0
        for (w in line.words) {
            spans.add(pos until pos + w.text.length)
            pos += w.text.length + 1
        }
        val taken = BooleanArray(line.words.size)
        val hits = ArrayList<PiiHit>()

        fun claim(kind: PiiKind, range: IntRange) {
            val idx = spans.indices.filter { i ->
                !taken[i] && spans[i].first <= range.last && range.first <= spans[i].last
            }
            if (idx.isEmpty()) return
            idx.forEach { taken[it] = true }
            hits.add(PiiHit(kind, text.substring(range), idx.map { line.words[it] }))
        }

        email.findAll(text).forEach { claim(PiiKind.EMAIL, it.range) }
        // An IBAN's digits can pass the card check, so IBANs go first.
        iban.findAll(text).forEach { claim(PiiKind.NUMBER, it.range) }
        card.findAll(text).filter { isCard(it.value) }.forEach { claim(PiiKind.CARD, it.range) }
        ssn.findAll(text).forEach { claim(PiiKind.NUMBER, it.range) }
        phone.findAll(text).filter { isPhone(it.value) }.forEach { claim(PiiKind.PHONE, it.range) }
        longNumber.findAll(text).forEach { claim(PiiKind.NUMBER, it.range) }
        return hits
    }

    private fun digits(s: String) = s.filter(Char::isDigit)

    /** 13 to 19 digits that pass the Luhn check every card number carries. */
    fun isCard(s: String): Boolean {
        val d = digits(s)
        if (d.length !in MIN_CARD_DIGITS..MAX_CARD_DIGITS) return false
        var sum = 0
        d.reversed().forEachIndexed { i, c ->
            var v = c - '0'
            if (i % 2 == 1) {
                v *= 2
                if (v > LUHN_DOUBLE_LIMIT) v -= LUHN_DOUBLE_LIMIT
            }
            sum += v
        }
        return sum % LUHN_MODULUS == 0
    }

    /**
     * A phone number has 10 to 15 digits, or 7 or more when it starts with + or an area code
     * in brackets. Dates are not phone numbers.
     */
    fun isPhone(s: String): Boolean {
        val n = digits(s).length
        if (date.matches(s.trim())) return false
        val marked = s.trimStart().let { it.startsWith("+") || it.startsWith("(") }
        val separated = s.any { it == ' ' || it == '-' || it == '.' }
        return when {
            n > MAX_PHONE_DIGITS -> false
            marked -> n >= MIN_PHONE_DIGITS
            else -> n >= MIN_BARE_PHONE_DIGITS && (separated || n == MIN_BARE_PHONE_DIGITS)
        }
    }
}
