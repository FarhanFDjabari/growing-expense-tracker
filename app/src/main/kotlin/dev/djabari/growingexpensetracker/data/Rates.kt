package dev.djabari.growingexpensetracker.data

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate

/** The user's own rate: 1 [from] is [rate] [to]. */
data class OwnRate(val from: String, val to: String, val rate: BigDecimal)

/**
 * What currencies are worth in each other. A rate that isn't known stays unknown and is never taken for 1.
 *
 * All amounts have the same number of decimals, whatever their currency, so converting one is only a multiplication.
 */
data class Rates(
    /** What 1 US dollar is in each currency, from a public table. */
    val perDollar: Map<String, BigDecimal> = emptyMap(),
    /** The day of that table. */
    val date: LocalDate? = null,
    /** They win over the table. */
    val own: List<OwnRate> = emptyList(),
) {
    fun own(from: String, to: String): BigDecimal? = own.firstNotNullOfOrNull {
        when {
            it.from == from && it.to == to -> it.rate
            it.from == to && it.to == from -> BigDecimal.ONE.divide(it.rate, PRECISION)
            else -> null
        }
    }

    /** What 1 [from] is in [to]. */
    fun rate(from: String, to: String): BigDecimal? {
        if (from == to) return BigDecimal.ONE
        direct(from, to)?.let { return it }
        // For a currency that isn't in the table, the user's own rate to another one is enough.
        return own.mapNotNull { if (it.from == from) it.to else if (it.to == from) it.from else null }
            .firstNotNullOfOrNull { between -> direct(between, to)?.multiply(direct(from, between), PRECISION) }
    }

    private fun direct(from: String, to: String): BigDecimal? = own(from, to) ?: perDollar(from)?.let { perDollar(to)?.divide(it, PRECISION) }

    private fun perDollar(code: String): BigDecimal? = if (code == DOLLAR) BigDecimal.ONE else perDollar[code]

    /** [amount] in minor units, rounded once. Null without a rate, or if it is too large to be an amount. */
    fun convert(amount: Long, from: String, to: String): Long? {
        if (from == to) return amount
        if (amount == 0L) return 0
        return rate(from, to)?.multiply(BigDecimal.valueOf(amount))?.setScale(0, RoundingMode.HALF_UP)?.toBigInteger()
            ?.takeIf { it.bitLength() < Long.SIZE_BITS }?.toLong()
    }

    companion object {
        const val DOLLAR = "USD"

        /** For a table that doesn't say how old it is. Any other one is newer. */
        val LONG_AGO: LocalDate = LocalDate.of(1970, 1, 1)
        private val PRECISION = MathContext(20)
    }
}

/**
 * A rate from a file or another server, or null if no two currencies can have it. A short text such as 1e999999999 is a
 * number too, and calculating with it or writing it out would fill the phone's memory.
 */
internal fun String.toRateOrNull(): BigDecimal? =
    takeIf { it.length <= 60 }?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 && it.wholeDigits in -14..15 }

/** How many digits are before the point. Negative for zeros after it. */
internal val BigDecimal.wholeDigits: Long get() = precision().toLong() - scale()
