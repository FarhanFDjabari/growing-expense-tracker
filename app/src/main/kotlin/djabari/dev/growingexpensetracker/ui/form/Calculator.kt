package djabari.dev.growingexpensetracker.ui.form

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The amount as it is typed on the app's own keypad: one number, or a small calculation such as "12.50+3×2".
 * A point is always the decimal separator here, whatever the phone's language shows.
 */
object Calculator {
    const val BACK = '⌫'
    private const val OPERATORS = "+−×÷"

    /** Enough for any amount, and never too long to show. */
    private const val MAX_DIGITS = 13

    /** [text] after pressing [key]. A key that makes no sense there changes nothing. */
    fun press(text: String, key: Char, decimals: Int): String {
        val number = text.takeLastWhile { it !in OPERATORS }
        return when (key) {
            BACK -> text.dropLast(1)
            '.' -> when {
                decimals == 0 || '.' in number -> text
                number.isEmpty() -> "${text}0."
                else -> "$text."
            }
            in OPERATORS -> when {
                text.isEmpty() -> text
                text.last() in OPERATORS || text.last() == '.' -> text.dropLast(1) + key
                else -> text + key
            }
            in '0'..'9' -> when {
                number == "0" -> text.dropLast(1) + key
                '.' in number -> if (number.substringAfter('.').length < decimals) text + key else text
                number.length < MAX_DIGITS -> text + key
                else -> text
            }
            else -> text
        }
    }

    fun isCalculation(text: String): Boolean = text.any { it in OPERATORS }

    /** The numbers and operators of [text], in order. */
    fun parts(text: String): List<String> = Regex("[$OPERATORS]|[0-9.]+").findAll(text).map { it.value }.toList()

    /**
     * The result in minor units, × and ÷ before + and −. An unfinished end such as "12+" is left out. Null if there
     * is no number yet, after dividing by zero, or if it is too large. The result may be 0 or less.
     */
    fun result(text: String, decimals: Int): Long? {
        val parts = parts(text).dropLastWhile { it in OPERATORS }
        if (parts.isEmpty()) return null
        // Everything before the last + or −, and the product being worked out.
        var sum = BigDecimal.ZERO
        var product = BigDecimal(parts.first())
        parts.drop(1).chunked(2).forEach { (operator, next) ->
            val number = BigDecimal(next)
            when (operator) {
                "×" -> product = product.multiply(number)
                "÷" -> {
                    if (number.signum() == 0) return null
                    product = product.divide(number, 10, RoundingMode.HALF_UP)
                }
                else -> {
                    sum += product
                    product = if (operator == "−") number.negate() else number
                }
            }
        }
        val minor = (sum + product).setScale(decimals, RoundingMode.HALF_UP).movePointRight(decimals).toBigInteger()
        return if (minor.bitLength() < Long.SIZE_BITS) minor.toLong() else null
    }
}
