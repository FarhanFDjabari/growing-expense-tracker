package djabari.dev.growingexpensetracker.ui

import djabari.dev.growingexpensetracker.data.Settings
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
        assertEquals("−$0.05", dollars.format(-5))
        assertEquals("¥12", yen.format(12))
    }

    @Test
    fun `leaves out decimals nobody uses, but never real ones`() {
        val rupiah = Money(Settings("IDR", 2), Locale.US, symbol = "Rp", hidesEmptyDecimals = true)
        assertEquals("Rp\u00a045,000", rupiah.format(4_500_000))
        assertEquals("−Rp\u00a045,000.50", rupiah.format(-4_500_050))
        assertEquals("$45.00", dollars.format(4500))
    }

    @Test
    fun `typed text is shown and calculated`() {
        assertEquals("1,234.5 × 3 +", dollars.display("1234.5×3+"))
        assertEquals("1.234,5", Money(Settings("EUR", 2), Locale.GERMANY).display("1234.5"))
        assertEquals("0.", dollars.display("0."))
        assertEquals("007", dollars.grouped("007"))
        assertEquals("1,234.5", dollars.grouped("1234,5"))
        assertEquals("3703.50", dollars.calculated("1234.5×3+"))
        assertEquals("", dollars.calculated(""))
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
