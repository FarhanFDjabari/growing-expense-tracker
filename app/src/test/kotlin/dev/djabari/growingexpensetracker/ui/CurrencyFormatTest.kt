package dev.djabari.growingexpensetracker.ui

import dev.djabari.growingexpensetracker.data.Settings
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

    @Test
    fun `an amount from the keypad can be below zero`() {
        val rupiah = Money.of(Settings("IDR", 2), indonesian)
        assertEquals(-150_050L, rupiah.typedAmount("1500.5", negative = true))
        assertEquals(300L, rupiah.typedAmount("5−8", negative = true))
        assertEquals(null, rupiah.typedAmount("", negative = true))
        // What a form keeps is read back as the same amount.
        listOf(-150_050L, 300L, 0L).forEach { assertEquals(it, rupiah.parse(rupiah.toInput(it), allowNegative = true)) }
    }

    @Test
    fun `two currencies never look the same`() {
        fun shown(locale: Locale, vararg codes: String) =
            Money.of(Settings(codes.first(), 2), locale, codes.toList()).let { main -> codes.map { main.of(it).format(5_00).replace(Money.SPACE, ' ') } }
        // Alone, a Singapore dollar is just $.
        assertEquals(listOf("$5.00"), shown(Locale.US, "SGD"))
        assertEquals(listOf("Rp 5", "$5.00", "SGD 5.00"), shown(Locale.US, "IDR", "USD", "SGD"))
        // Only one is $, and every other dollar has its code. What isn't a dollar keeps its symbol.
        assertEquals(listOf("$5.00", "AUD 5.00", "CAD 5.00", "HKD 5.00", "TWD 5", "R$5.00"), shown(Locale.US, "USD", "AUD", "CAD", "HKD", "TWD", "BRL"))
        // On a phone from Singapore, that is its own.
        assertEquals(listOf("$5.00", "USD 5.00", "AUD 5.00"), shown(Locale.forLanguageTag("en-SG"), "SGD", "USD", "AUD"))
        assertEquals(listOf("$5.00"), shown(Locale.forLanguageTag("en-ID"), "USD").map { it.replace(',', '.') })
        for (tag in listOf("en-ID", "id-ID")) assertEquals(listOf("Rp 5", "SGD 5.00"), shown(Locale.forLanguageTag(tag), "IDR", "SGD").map { it.replace(',', '.') })
        assertEquals(listOf("Rp 5", "$5.00", "SGD 5.00"), shown(Locale.forLanguageTag("en-ID"), "IDR", "USD", "SGD"))
        // The space is what the standard for each language says, not ours: letters keep apart from the number, and signs don't.
        assertEquals(listOf("Rp 5.00", "US$5.00"), listOf("IDR", "USD").map { code ->
            (android.icu.text.NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-ID"))).apply { currency = android.icu.util.Currency.getInstance(code); minimumFractionDigits = 2 }.format(5).replace(Money.SPACE, ' ').replace(',', '.')
        })
        for (locale in listOf(Locale.US, Locale.GERMANY, Locale.forLanguageTag("id-ID"), Locale.JAPAN)) {
            val codes = arrayOf("USD", "SGD", "AUD", "IDR", "JPY", "CNY", "EUR", "GBP", "HKD")
            assertEquals(codes.size, shown(locale, *codes).toSet().size, "$locale: ${shown(locale, *codes)}")
        }
    }

    @Test
    fun `about an amount leaves out what nobody can know`() {
        val money = Money.of(Settings("USD", 2), Locale.US)
        assertEquals(listOf("$3,254", "−$3,255", "$99.99", "$100", "$0.05"), listOf(3_254_01L, -3_254_50, 99_99, 100_04, 5).map(money::about))
        assertEquals("Rp 4,605,542", Money.of(Settings("IDR", 2), Locale.US).about(4_605_542_07).replace(Money.SPACE, ' '))
        assertEquals("$3,254", Money.of(Settings("USD", 4), Locale.US).about(3_254_0100))
    }
}
