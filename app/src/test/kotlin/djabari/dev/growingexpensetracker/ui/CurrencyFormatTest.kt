package djabari.dev.growingexpensetracker.ui

import androidx.compose.ui.text.AnnotatedString
import djabari.dev.growingexpensetracker.data.Settings
import djabari.dev.growingexpensetracker.ui.form.AmountGrouping
import java.util.Currency
import java.util.Locale
import kotlin.random.Random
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

    /** The cursor always lands on a real place, and every character typed is still shown. */
    @Test
    fun `separators while typing keep the cursor right`() {
        val random = Random(3)
        listOf(english, indonesian, Locale.forLanguageTag("ar-EG"), Locale.forLanguageTag("hi-IN")).forEach { locale ->
            val grouping = AmountGrouping(Money.of(Settings("USD", 2), locale))
            repeat(500) {
                val whole = List(random.nextInt(1, 12)) { random.nextInt(10) }.joinToString("")
                val typed = listOf("", "-").random(random) + whole + listOf("", ".", ",5", ".25").random(random)
                val shown = grouping.filter(AnnotatedString(typed))
                val map = shown.offsetMapping
                val places = (0..typed.length).map(map::originalToTransformed)
                assertEquals(places.sorted().distinct(), places, "$typed ${shown.text}")
                assertEquals(shown.text.length, places.last())
                (0..typed.length).forEach { assertEquals(it, map.transformedToOriginal(places[it]), "$typed ${shown.text} at $it") }
                (0..shown.text.length).forEach { assertTrue(map.transformedToOriginal(it) in 0..typed.length) }
            }
        }
        val english = AmountGrouping(Money.of(Settings("USD", 2), english))
        assertEquals("4,000,000", english.filter(AnnotatedString("4000000")).text.text)
        assertEquals("-1,000.5", english.filter(AnnotatedString("-1000,5")).text.text)
        // Not an amount the app would accept, so nothing pretends it is one.
        assertEquals("1,000,00", english.filter(AnnotatedString("1,000,00")).text.text)
    }
}
