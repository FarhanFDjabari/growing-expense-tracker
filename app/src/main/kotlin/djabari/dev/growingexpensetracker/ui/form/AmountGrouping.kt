package djabari.dev.growingexpensetracker.ui.form

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import djabari.dev.growingexpensetracker.ui.Money

/**
 * Shows thousands separators while typing. The text itself stays without them, so there is still only one way to
 * read it. Text that isn't an amount is shown as it is.
 */
class AmountGrouping(private val money: Money) : VisualTransformation {
    private val amount = Regex(if (money.decimals == 0) "-?[0-9]+" else "-?[0-9]+([.,][0-9]{0,${money.decimals}})?")

    override fun filter(text: AnnotatedString): TransformedText {
        if (!amount.matches(text)) return TransformedText(text, OffsetMapping.Identity)
        val minus = if (text.text.startsWith('-')) "-" else ""
        val shown = minus + money.grouped(text.text.removePrefix("-"))
        // Everything that was typed is still there in the same order, so only the separators have to be counted.
        val added = BooleanArray(shown.length)
        var typed = 0
        shown.forEachIndexed { i, char ->
            // Compared by what they are, because some languages have digits of their own.
            if (typed < text.length && (char.isDigit() || !text[typed].isDigit())) typed++ else added[i] = true
        }
        return TransformedText(AnnotatedString(shown), Offsets(added, text.length))
    }

    private class Offsets(private val added: BooleanArray, private val length: Int) : OffsetMapping {
        override fun transformedToOriginal(offset: Int): Int = (0 until offset).count { !added[it] }

        override fun originalToTransformed(offset: Int): Int {
            if (offset == length) return added.size
            var typed = 0
            // Behind the separators in front of the character, next to which it is typed.
            return added.indices.first { !added[it] && typed++ == offset }
        }
    }

    override fun equals(other: Any?) = other is AmountGrouping && other.money === money
    override fun hashCode() = money.hashCode()
}
