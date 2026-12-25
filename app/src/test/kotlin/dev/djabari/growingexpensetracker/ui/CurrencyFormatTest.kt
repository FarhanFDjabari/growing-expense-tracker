package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.text.input.TextFieldState
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.form.AmountGrouping
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What needs Android's own knowledge of currencies and languages. */
@RunWith(RobolectricTestRunner::class)
class CurrencyFormatTest {
    private val english = Locale.US
    private val indonesian = Locale.forLanguageTag("id-ID")
    private fun String.plain() = replace('\u00a0', ' ').replace('\u202f', ' ')

    @Test
    fun `every currency gets the symbol people use`() {
        fun shown(code: String, decimals: Int, locale: Locale) = Money.of(Settings(code, decimals), locale).format(-1_234_500).plain()
        assertEquals("−Rp 12,345", shown("IDR", 2, english))
        assertEquals("−Rp 12.345", shown("IDR", 2, indonesian))
        assertEquals("−$12,345.00", shown("USD", 2, english))
        assertEquals("−12.345,00 €", shown("EUR", 2, Locale.GERMANY))
        assertEquals("−¥1,234,500", shown("JPY", 0, english))
        assertEquals("−₹12,345.00", shown("INR", 2, english))
        assertEquals("−RM 12,345.00", shown("MYR", 2, english))
        // Its own symbol is Arabic, which would change the reading direction.
        assertEquals("−AED 12,345.00", shown("AED", 2, english))
    }

    @Test
    fun `cents that exist are always shown`() {
        val rupiah = Money.of(Settings("IDR", 2), indonesian)
        assertEquals("Rp 1.234.567,89", rupiah.format(123_456_789).plain())
        assertEquals("Rp 45.000", rupiah.format(4_500_000).plain())
        assertEquals(123_456_789L, rupiah.parse("1234567,89"))
        assertEquals("1.234,5", rupiah.display("1234.5"))
    }

    @Test
    fun `more decimals are only shown if they say something`() {
        val dollars = Money.of(Settings("USD", 4), english)
        assertEquals("$12.50", dollars.format(125_000).plain())
        assertEquals("$12.3456", dollars.format(123_456).plain())
        val rupiah = Money.of(Settings("IDR", 4), indonesian)
        assertEquals(listOf("Rp 45", "Rp 45,125"), listOf(450_000L, 451_250L).map { rupiah.format(it).plain() })
    }

    @Test
    fun `a day has its weekday, and its year only if that isn't clear`() {
        val today = LocalDate.parse("2026-12-26")
        assertEquals("Fri, Dec 25", LocalDate.parse("2026-12-25").withWeekday(today, english))
        assertEquals("Wed, Dec 31, 2025", LocalDate.parse("2025-12-31").withWeekday(today, english))
        assertEquals("Jum, 25 Des", LocalDate.parse("2026-12-25").withWeekday(today, indonesian))
        Locale.getAvailableLocales().forEach { today.withWeekday(LocalDate.parse("2020-01-01"), it) }
    }

    @Test
    fun `short amounts start at a million`() {
        val rupiah = Money.of(Settings("IDR", 2), english)
        assertEquals("Rp 999,999", rupiah.short(99_999_900).plain())
        assertEquals("Rp 3.02M", rupiah.short(302_200_000).plain())
        assertEquals("−Rp 61.2M", rupiah.short(-6_119_300_000).plain())
        assertEquals("Rp 3,02 jt", Money.of(Settings("IDR", 2), indonesian).short(302_200_000).plain())
    }

    /** Whatever currency and language: the digits are complete and the symbol never touches a letter. */
    @Test
    fun `no currency and language breaks the format`() {
        Currency.getAvailableCurrencies().filter { it.defaultFractionDigits >= 0 }.forEach { currency ->
            listOf(english, indonesian, Locale.GERMANY, Locale.forLanguageTag("ar-EG"), Locale.forLanguageTag("hi-IN")).forEach { locale ->
                val money = Money.of(Settings(currency.currencyCode, currency.defaultFractionDigits), locale)
                val text = money.format(-1_234_567)
                val digits = text.filter { it.isDigit() }.map { Character.getNumericValue(it) }.joinToString("")
                assertTrue(digits == "1234567", "$currency $locale: $text")
                assertTrue(text.startsWith("−") && !Regex("[A-Za-z][0-9]").containsMatchIn(text), "$currency $locale: $text")
            }
        }
    }

    private fun Money.whileTyping(typed: String): String {
        val field = TextFieldState(typed)
        field.edit { with(AmountGrouping(this@whileTyping)) { transformOutput() } }
        return field.text.toString().plain()
    }

    @Test
    fun `separators appear while typing`() {
        val dollars = Money.of(Settings("USD", 2), english)
        assertEquals("4,000,000", dollars.whileTyping("4000000"))
        assertEquals("-1,000.5", dollars.whileTyping("-1000,5"))
        assertEquals("1,000.", dollars.whileTyping("1000."))
        assertEquals("007", dollars.whileTyping("007"))
        assertEquals("1.000,25", Money.of(Settings("IDR", 2), indonesian).whileTyping("1000.25"))
        // Not an amount the app would accept, so nothing pretends it is one.
        listOf("", "-", "1,000,00", "1.000", "abc").forEach { assertEquals(it, dollars.whileTyping(it)) }
    }
}
