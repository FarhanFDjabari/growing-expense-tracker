package djabari.dev.growingexpensetracker.ui.form

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.insert
import djabari.dev.growingexpensetracker.ui.Money

/**
 * Shows thousands separators while typing. The text itself stays without them, so there is still only one way to
 * read it. Text that isn't an amount is shown as it is.
 */
class AmountGrouping(private val money: Money) : OutputTransformation {
    private val amount = Regex(if (money.decimals == 0) "-?[0-9]+" else "-?[0-9]+([.,][0-9]{0,${money.decimals}})?")

    override fun TextFieldBuffer.transformOutput() {
        val typed = asCharSequence().toString()
        if (!amount.matches(typed)) return
        val start = if (typed.startsWith('-')) 1 else 0
        val whole = typed.drop(start).takeWhile { it.isDigit() }
        val end = start + whole.length
        if (end < typed.length) replace(end, end + 1, money.decimalMark.toString())
        // The digits stay the ones that were typed. Only what is between them is added.
        money.grouped(whole).forEachIndexed { i, char -> if (!char.isDigit()) insert(start + i, char.toString()) }
    }
}
