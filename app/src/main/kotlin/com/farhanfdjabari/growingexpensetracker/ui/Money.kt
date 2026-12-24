package com.farhanfdjabari.growingexpensetracker.ui

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Amounts are whole numbers in minor units (cents), and never pass through Double. */
class Money(private val currency: Currency, private val locale: Locale = Locale.getDefault()) {
    private val decimals = currency.defaultFractionDigits.coerceAtLeast(0)

    fun format(minor: Long): String = NumberFormat.getCurrencyInstance(locale)
        .also {
            it.currency = currency
            it.minimumFractionDigits = decimals
            it.maximumFractionDigits = decimals
        }
        .format(BigDecimal.valueOf(minor, decimals))

    /**
     * Null if [text] isn't a clear amount. A point and a comma both work as the decimal separator, and
     * thousands separators are refused, so "1.000" is never quietly read as 1 where it means a thousand.
     */
    fun parse(text: String): Long? {
        val clean = text.trim().replace(',', '.')
        val pattern = if (decimals == 0) "[0-9]+" else "[0-9]+(\\.[0-9]{1,$decimals})?"
        if (!Regex(pattern).matches(clean)) return null
        val minor = BigDecimal(clean).movePointRight(decimals).toBigIntegerExact()
        return if (minor.bitLength() < Long.SIZE_BITS) minor.toLong() else null
    }
}
