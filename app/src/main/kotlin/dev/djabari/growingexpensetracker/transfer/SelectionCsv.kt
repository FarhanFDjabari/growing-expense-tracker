package dev.djabari.growingexpensetracker.transfer

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Book
import java.math.BigDecimal

/**
 * Some transactions as a table for people and spreadsheets. Not the format of the backup: restoring that replaces
 * everything, and this is only a part.
 */
object SelectionCsv {
    private val HEADER = listOf("Date", "Time", "Type", "Kind", "Amount", "Currency", "Account", "To account", "Arrived", "Arrived currency", "Category", "Person", "Paid", "Notes")

    fun write(book: Book, ids: Set<Long>): String {
        val decimals = requireNotNull(book.settings) { "There are no transactions before a currency is chosen" }.decimals
        fun amount(minor: Long) = BigDecimal.valueOf(minor, decimals).toPlainString()
        val rows = book.ledger.transactions.filter { it.id in ids }
            .sortedWith(compareBy({ it.date }, { book.details[it.id]?.time }, { it.id }))
            .map {
                val details = book.details[it.id]
                listOf(
                    it.date.toString(), details?.time?.toString(), it.direction.name.lowercase(), it.kind.takeIf { kind -> kind != Kind.DEFAULT }?.name?.lowercase(),
                    amount(if (it.direction == Direction.EXPENSE) -it.amount else it.amount), book.currencyOf(it),
                    written(book.sourceNames[it.sourceId]), written(book.sourceNames[it.toSourceId]),
                    it.arrived?.let(::amount), it.arrived?.let { _ -> book.currencyOf(it.toSourceId) },
                    written(book.categoryNames[it.categoryId]), written(details?.person), if (it.paid) "yes" else if (book.isSkipped(it)) "skipped" else "no", written(details?.notes),
                ).map { cell -> cell.orEmpty() }
            }
        return Csv.write(listOf(HEADER) + rows)
    }

    private fun written(text: String?): String? = safe(Csv.plain(text))

    /** A spreadsheet would run it as a formula. Numbers never come from the user's text, so they stay as they are. */
    private fun safe(text: String?): String? = if (text != null && text.isNotEmpty() && text[0] in "=+-@'\t\r") "'$text" else text
}
