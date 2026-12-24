package com.farhanfdjabari.growingexpensetracker.ui

import com.farhanfdjabari.growingexpensetracker.data.Settings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyTest {
    private val dollars = Money(Settings("USD", 2), Locale.US)
    private val yen = Money(Settings("JPY", 0), Locale.US)

    @Test
    fun `reads clear amounts exactly`() {
        assertEquals(1250, dollars.parse("12.50"))
        assertEquals(1250, dollars.parse(" 12,5 "))
        assertEquals(1200, dollars.parse("12"))
        assertEquals(10, dollars.parse("0.10"))
        assertEquals(12, yen.parse("12"))
    }

    @Test
    fun `refuses anything unclear`() {
        listOf("", ".", "12.", ".5", "1.000", "1,000", "1,000.00", "-5", "+5", "1e3", "abc", "9".repeat(30))
            .forEach { assertNull(dollars.parse(it), it) }
        assertNull(yen.parse("12.5"))
    }

    @Test
    fun `shows amounts too large for Double exactly`() {
        assertEquals("$90,071,992,547,409.93", dollars.format(9_007_199_254_740_993))
        assertEquals("-$0.05", dollars.format(-5))
        assertEquals("¥12", yen.format(12))
    }

    @Test
    fun `editing text reads back as the same amount`() {
        listOf(0L, 5, 100, 1250, 100_000, -5, -1250, 9_007_199_254_740_993).forEach {
            assertEquals(it, dollars.parse(dollars.toInput(it), allowNegative = true))
            assertEquals(it, yen.parse(yen.toInput(it), allowNegative = true))
        }
        assertEquals("12", dollars.toInput(1200))
        assertEquals("12.50", dollars.toInput(1250))
    }
}
