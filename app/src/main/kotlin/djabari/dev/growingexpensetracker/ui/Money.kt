package djabari.dev.growingexpensetracker.ui

import djabari.dev.growingexpensetracker.data.Settings
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Amounts are whole numbers in minor units (cents), and never pass through Double. */
class Money(private val settings: Settings, private val locale: Locale = Locale.getDefault()) {
    private val decimals = settings.decimals

    val symbol: String get() = Currency.getInstance(settings.currency).getSymbol(locale)

    fun format(minor: Long): String = NumberFormat.getCurrencyInstance(locale)
        .also {
            it.currency = Currency.getInstance(settings.currency)
            it.minimumFractionDigits = decimals
            it.maximumFractionDigits = decimals
        }
        .format(BigDecimal.valueOf(minor, decimals))

    /** The text [parse] reads back as the same amount, for editing. */
    fun toInput(minor: Long): String {
        val amount = BigDecimal.valueOf(minor, decimals)
        return if (minor % BigDecimal.TEN.pow(decimals).toLong() == 0L) amount.toBigInteger().toString() else amount.toPlainString()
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
}
