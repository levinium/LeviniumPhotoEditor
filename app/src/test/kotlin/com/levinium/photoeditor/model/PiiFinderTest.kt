package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiiFinderTest {

    /** A line whose words sit side by side, 10 px per character. */
    private fun line(text: String): OcrLine {
        var x = 0f
        return OcrLine(
            text.split(' ').map { w ->
                OcrWord(w, R(x, 0f, x + w.length * 10, 20f)).also { x += (w.length + 1) * 10 }
            },
        )
    }

    private fun kinds(text: String) = PiiFinder.find(listOf(line(text))).map { it.kind to it.text }

    @Test
    fun emails() {
        val address = "jane.doe+news@mail.example.co.uk"
        assertEquals(listOf(PiiKind.EMAIL to address), kinds("Write to $address today"))
    }

    @Test
    fun emailJoinedToLabelHidesTheWholeWord() {
        val hit = PiiFinder.find(listOf(line("Email:me@x.org"))).single()
        assertEquals(PiiKind.EMAIL, hit.kind)
        assertEquals(R(0f, 0f, 140f, 20f), hit.rect)
    }

    @Test
    fun cardNumbersNeedLuhn() {
        assertEquals(listOf(PiiKind.CARD to "4111 1111 1111 1111"), kinds("Card 4111 1111 1111 1111 exp 12/29"))
        assertTrue(kinds("Ref 4111 1111 1111 1112").none { it.first == PiiKind.CARD })
        assertTrue(PiiFinder.isCard("5555-5555-5555-4444"))
        assertFalse(PiiFinder.isCard("1234"))
    }

    @Test
    fun cardSpanningWordsCoversAllOfThem() {
        val hit = PiiFinder.find(listOf(line("Card 4111 1111 1111 1111 exp"))).single()
        assertEquals(4, hit.words.size)
        assertEquals(R(50f, 0f, 240f, 20f), hit.rect)
    }

    @Test
    fun phoneNumbers() {
        assertEquals(listOf(PiiKind.PHONE to "(212) 555-0147"), kinds("Call (212) 555-0147 now"))
        assertEquals(listOf(PiiKind.PHONE to "+44 20 7946 0958"), kinds("UK +44 20 7946 0958"))
        assertEquals(listOf(PiiKind.PHONE to "212-555-0147"), kinds("Cell 212-555-0147"))
        assertEquals(listOf(PiiKind.PHONE to "2125550147"), kinds("tel 2125550147"))
    }

    @Test
    fun datesTimesAndPricesAreNotPersonalData() {
        assertEquals(emptyList<Any>(), kinds("Due 2026-12-17 at 14:30"))
        assertEquals(emptyList<Any>(), kinds("12/17/2026 total 1,234.56"))
        assertEquals(emptyList<Any>(), kinds("Order of 3 items, 2 shipped"))
    }

    @Test
    fun idAndAccountNumbers() {
        assertEquals(listOf(PiiKind.NUMBER to "123-45-6789"), kinds("SSN 123-45-6789"))
        assertEquals(listOf(PiiKind.NUMBER to "GB82 WEST 1234 5698 7654 32"), kinds("IBAN GB82 WEST 1234 5698 7654 32"))
        assertEquals(listOf(PiiKind.NUMBER to "000123456789"), kinds("Account 000123456789"))
    }

    @Test
    fun eachWordBelongsToOneHit() {
        val hits = PiiFinder.find(listOf(line("a@b.co 4111111111111111 (212) 555-0147")))
        assertEquals(listOf(PiiKind.EMAIL, PiiKind.CARD, PiiKind.PHONE), hits.map { it.kind })
        val words = hits.flatMap { it.words }
        assertEquals(words.size, words.toSet().size)
    }
}
