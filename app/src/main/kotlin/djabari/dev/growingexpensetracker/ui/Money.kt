package djabari.dev.growingexpensetracker.ui

import djabari.dev.growingexpensetracker.data.Settings
import djabari.dev.growingexpensetracker.ui.form.Calculator
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Amounts are whole numbers in minor units (cents), and never pass through Double. */
class Money(
    private val settings: Settings,
    private val locale: Locale = Locale.getDefault(),
    /** Leaves out ".00". For currencies whose smallest unit exists on paper but isn't used, such as IDR. */
    private val hidesEmptyDecimals: Boolean = false,
) {
    val decimals = settings.decimals

    val symbol: String get() = Currency.getInstance(settings.currency).getSymbol(locale)

    /** One whole unit, such as a dollar, in minor units. */
    val whole: Long = BigDecimal.TEN.pow(decimals).toLong()

    /** What was typed on the app's keypad, the way this language writes numbers. */
    fun display(typed: String): String = Calculator.parts(typed).joinToString(" ") { part ->
        if (!part.first().isDigit()) return@joinToString part
        val whole = NumberFormat.getIntegerInstance(locale).format(BigDecimal(part.substringBefore('.')))
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        if ('.' in part) whole + separator + part.substringAfter('.') else whole
    }

    /** The amount typed on the app's keypad as the text [parse] reads, or empty if there is none yet. */
    fun calculated(typed: String): String = Calculator.result(typed, decimals)?.let(::toInput).orEmpty()

    fun press(typed: String, key: Char): String = Calculator.press(typed, key, decimals)

    fun format(minor: Long): String = NumberFormat.getCurrencyInstance(locale)
        .also {
            it.currency = Currency.getInstance(settings.currency)
            it.minimumFractionDigits = if (hidesEmptyDecimals && minor % whole == 0L) 0 else decimals
            it.maximumFractionDigits = decimals
        }
        .format(BigDecimal.valueOf(minor, decimals))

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
        fun of(settings: Settings): Money {
            val cashDigits = android.icu.util.Currency.getInstance(settings.currency)
                .getDefaultFractionDigits(android.icu.util.Currency.CurrencyUsage.CASH)
            return Money(settings, hidesEmptyDecimals = cashDigits == 0)
        }
    }
}
