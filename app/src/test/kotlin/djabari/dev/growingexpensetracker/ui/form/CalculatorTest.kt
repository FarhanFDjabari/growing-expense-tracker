package djabari.dev.growingexpensetracker.ui.form

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalculatorTest {
    private fun type(keys: String, decimals: Int = 2) = keys.fold("") { text, key -> Calculator.press(text, key, decimals) }

    @Test
    fun `keys that make no sense change nothing`() {
        assertEquals("", type("+×"))
        assertEquals("0.5", type(".5"))
        assertEquals("12.34", type("12.3456"))
        assertEquals("1.2", type("1.2."))
        assertEquals("5", type("05"))
        assertEquals("0", type("000"))
        assertEquals("12−3", type("12+−3"))
        assertEquals("12+3", type("12.+3"))
        assertEquals("125", type("12.5", decimals = 0))
        assertEquals("1", type("12⌫"))
        assertEquals("", type("⌫"))
        assertEquals(13, type("9".repeat(30)).length)
    }

    @Test
    fun `calculates in the usual order`() {
        assertEquals(1850, Calculator.result("12.50+3×2", 2))
        assertEquals(400, Calculator.result("10−2×3", 2))
        assertEquals(333, Calculator.result("10÷3", 2))
        assertEquals(1000, Calculator.result("10÷3×3", 2))
        assertEquals(3, Calculator.result("10÷4", 0))
        assertEquals(1200, Calculator.result("12+", 2))
        assertEquals(-100, Calculator.result("1−2", 2))
    }

    @Test
    fun `has no result without a number, after dividing by zero, or when too large`() {
        assertNull(Calculator.result("", 2))
        assertNull(Calculator.result("5÷0", 2))
        assertNull(Calculator.result(List(4) { "9".repeat(13) }.joinToString("×"), 2))
    }

    /** Whatever is typed: no crash, and sums are exact. */
    @Test
    fun `random keys`() {
        val random = Random(7)
        repeat(20_000) {
            val text = type(String(CharArray(random.nextInt(25)) { "0123456789.+−×÷⌫".random(random) }))
            Calculator.result(text, 2)
            val numbers = List(5) { BigDecimal(random.nextInt(1_000_000)).movePointLeft(2) }
            val sum = numbers.reduce(BigDecimal::add).setScale(2, RoundingMode.UNNECESSARY)
            assertEquals(sum.unscaledValue().toLong(), Calculator.result(numbers.joinToString("+") { it.toPlainString() }, 2))
        }
    }
}
