package dev.djabari.growingexpensetracker.ui

import android.icu.text.CompactDecimalFormat
import android.icu.util.ULocale
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.form.Calculator
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

/**
 * Amounts are whole numbers in minor units (cents), and never pass through Double.
 *
 * How an amount looks: a real minus sign, then the symbol, apart from the number if it is made of letters, then the
 * number the way the phone's language writes it. "−Rp 45,000", "$12.50", "12,50 €".
 */
class Money(
    private val settings: Settings,
    private val locale: Locale = Locale.getDefault(),
    val symbol: String = Currency.getInstance(settings.currency).getSymbol(locale),
    /** Leaves out ".00". For currencies whose smallest unit exists on paper but isn't used, such as IDR. */
    val hidesEmptyDecimals: Boolean = false,
    /** How many decimals are always written. More of them are only shown if they aren't 0. */
    val usualDecimals: Int = 2,
    /** The currencies that can appear next to each other. Their symbols must differ. */
    private val used: List<String> = emptyList(),
) {
    private val others = mutableMapOf<String, Money>()

    /** For amounts in another currency. They have the same number of decimals. */
    fun of(code: String): Money =
        if (code == settings.currency || code.isEmpty()) this else others.getOrPut(code) { of(settings.copy(currency = code), locale, used + settings.currency + code) }

    val decimals = settings.decimals
    val currency = settings.currency

    /** One whole unit, such as a dollar, in minor units. */
    val whole: Long = BigDecimal.TEN.pow(decimals).toLong()

    private val symbolLast = (NumberFormat.getCurrencyInstance(locale) as? DecimalFormat)?.toPattern()
        ?.substringBefore(';')?.let { it.indexOf('¤') > it.indexOfFirst { char -> char == '0' || char == '#' } } == true
    val decimalMark = DecimalFormatSymbols.getInstance(locale).decimalSeparator

    fun format(minor: Long): String = sign(minor) + withSymbol(digits(minor))

    /** Without the symbol, for a table that names the currency once. */
    fun plain(minor: Long): String = sign(minor) + digits(minor)

    /** Making one takes far longer than using it, which counts where there are thousands of amounts. Only for one thread at a time. */
    private val number: NumberFormat by lazy { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = decimals } }

    private fun digits(minor: Long): String = synchronized(this) {
        number.minimumFractionDigits = if (hidesEmptyDecimals && minor % whole == 0L) 0 else minOf(decimals, usualDecimals)
        number.format(BigDecimal.valueOf(minor, decimals).abs())
    }

    /** Without cents from a hundred on, for what was converted and isn't exact anyway. */
    fun about(minor: Long): String = format(if (abs(minor) >= 100 * whole) BigDecimal.valueOf(minor, decimals).setScale(0, RoundingMode.HALF_UP).movePointRight(decimals).toLong() else minor)
        .let { if (abs(minor) >= 100 * whole) it.removeSuffix("$decimalMark${"0".repeat(minOf(decimals, usualDecimals))}") else it }

    /**
     * Rounded from a million on, such as "Rp 3.02M". Only for amounts that explain another one next to them. The
     * amount a component is about is always exact.
     */
    fun short(minor: Long): String {
        val units = abs(minor / whole)
        if (units < 1_000_000) return format(minor)
        val compact = CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT)
        compact.maximumSignificantDigits = 3
        return sign(minor) + withSymbol(compact.format(units))
    }

    fun withSymbol(number: String): String = when {
        symbolLast -> "$number$SPACE$symbol"
        symbol.last().category != CharCategory.CURRENCY_SYMBOL -> "$symbol$SPACE$number"
        else -> "$symbol$number"
    }

    private fun sign(minor: Long) = if (minor < 0) "−" else ""

    /** What was typed on the app's keypad, the way this language writes numbers. */
    fun display(typed: String): String = Calculator.parts(typed).joinToString(" ") { if (it.first().isDigit()) grouped(it) else it }

    /** [typed] has at most one decimal separator, a point or a comma. Every other character stays where it is. */
    fun grouped(typed: String): String {
        val whole = typed.takeWhile { it.isDigit() }
        val rest = typed.drop(whole.length)
        val digits = if (whole.isEmpty()) "" else group(whole)
        return if (rest.isEmpty()) digits else digits + decimalMark + rest.drop(1)
    }

    /** Not by formatting the number, because a zero the user typed in front must not disappear. */
    private fun group(digits: String): String {
        val zeros = digits.takeWhile { it == '0' }.dropLast(if (digits.all { it == '0' }) 1 else 0)
        return zeros + NumberFormat.getIntegerInstance(locale).format(BigDecimal(digits.drop(zeros.length)))
    }

    /** The amount typed on the app's keypad, or null if there is none yet. */
    fun typedAmount(typed: String, negative: Boolean = false): Long? = Calculator.result(typed, decimals)?.let { if (negative) -it else it }

    /** The amount typed on the app's keypad as the text [parse] reads, or empty if there is none yet. */
    fun calculated(typed: String): String = Calculator.result(typed, decimals)?.let(::toInput).orEmpty()

    fun press(typed: String, key: Char): String = Calculator.press(typed, key, decimals)

    /** The text [parse] reads back as the same amount, for editing. */
    fun toInput(minor: Long): String {
        val amount = BigDecimal.valueOf(minor, decimals)
        return if (minor % whole == 0L) amount.toBigInteger().toString() else amount.toPlainString()
    }

    /**
     * Null if [text] isn't a clear amount. A point and a comma both work as the decimal separator, and
     * thousands separators are refused, so "1.000" is never quietly read as 1 where it means a thousand.
     */
    fun parse(text: String, allowNegative: Boolean = false): Long? {
        val clean = text.trim().replace(',', '.')
        val sign = if (allowNegative) "-?" else ""
        val pattern = if (decimals == 0) "$sign[0-9]+" else "$sign[0-9]+(\\.[0-9]{1,$decimals})?"
        if (!Regex(pattern).matches(clean)) return null
        val minor = BigDecimal(clean).movePointRight(decimals).toBigIntegerExact()
        return if (minor.bitLength() < Long.SIZE_BITS) minor.toLong() else null
    }

    companion object {
        /** Keeps the symbol and its number on one line. */
        const val SPACE = '\u00a0'

        /** In the main currency of [book]. */
        fun of(book: Book, locale: Locale = Locale.getDefault()): Money = of(checkNotNull(book.settings), locale, book.currencies)

        fun of(settings: Settings, locale: Locale = Locale.getDefault(), used: List<String> = emptyList()): Money {
            val cashDigits = android.icu.util.Currency.getInstance(settings.currency)
                .getDefaultFractionDigits(android.icu.util.Currency.CurrencyUsage.CASH)
            val usual = android.icu.util.Currency.getInstance(settings.currency).defaultFractionDigits.coerceAtLeast(2)
            return Money(settings, locale, symbolOf(settings.currency, locale, used), hidesEmptyDecimals = cashDigits == 0, usual, used)
        }

        /**
         * The symbol people use. Many languages only know the code of a foreign currency, such as IDR. Then the symbol from its
         * own country is used, Rp, unless another currency in use has the same one.
         *
         * Only one currency is $: the dollar of the phone's own country, and everywhere else that of the US. Next to other
         * currencies, every other dollar has its code, such as SGD and AUD.
         */
        private fun symbolOf(code: String, locale: Locale, used: List<String>): String {
            val symbol = symbolOf(code, locale)
            if (code == theDollar(locale)) return "$"
            if ('$' in symbol && code.endsWith('D') && used.any { it != code }) return code
            // People take ¥ for a yen, also while they have no yen themselves.
            val isShared = used.any { it != code && symbolOf(it, locale) == symbol } ||
                (used.any { it != code } && KNOWN_EVERYWHERE.any { it != code && atHome(it) == symbol })
            // What the phone's language calls it is never the one that has to give way.
            return if (isShared && android.icu.util.Currency.getInstance(code).getSymbol(locale) == code) code else symbol
        }

        private fun symbolOf(code: String, locale: Locale): String {
            val currency = android.icu.util.Currency.getInstance(code)
            val here = currency.getSymbol(locale)
            if (here != code) return here
            // A symbol written from right to left would mix up the order next to a number written from left to right.
            return atHome(code).takeIf { symbol -> symbol.isNotEmpty() && symbol.all { it < '\u0590' || it in '\u2000'..'\u20cf' } } ?: code
        }

        /** The one that is just $ on this phone. */
        private fun theDollar(locale: Locale): String {
            val own = android.icu.util.Currency.getInstance(locale)
            return if (own != null && own.getSymbol(locale) == "$") own.currencyCode else "USD"
        }

        /** The first two letters of a currency code are its country. */
        private fun atHome(code: String): String =
            android.icu.util.Currency.getInstance(code).getSymbol(ULocale.addLikelySubtags(ULocale("und_${code.take(2)}")))

        private val KNOWN_EVERYWHERE = listOf("GBP", "JPY")
    }
}
