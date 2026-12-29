package dev.djabari.growingexpensetracker.transfer

import androidx.annotation.StringRes
import calculation.BudgetCycle
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.ui.textId
import java.math.BigDecimal

/**
 * An Excel file for people: with names instead of IDs, in the language of the app, and with real numbers and dates. It can't
 * be imported again, because it doesn't say everything. [Backup] does.
 */
class ExcelExport(private val book: Book, private val text: (id: Int) -> String) {
    private val decimals = requireNotNull(book.settings) { "There is nothing to export before a currency is chosen" }.decimals

    /** Everything that can be read as a table. */
    fun everything(): ByteArray = Workbook.write(listOf(transactions(book.ledger.transactions), accounts(), budgets()), decimals)

    /** Only the transactions with these [ids]. */
    fun only(ids: Set<Long>): ByteArray = Workbook.write(listOf(transactions(book.ledger.transactions.filter { it.id in ids })), decimals)

    private fun transactions(some: List<Transaction>) = sheet(
        R.string.transactions,
        listOf(
            R.string.date, R.string.time, R.string.direction, R.string.kind, R.string.amount, R.string.currency, R.string.account, R.string.category, R.string.notes,
            R.string.status, R.string.due_date, R.string.person, R.string.to_account, R.string.amount_arrived, R.string.currency_arrived,
        ),
        some.sortedWith(compareBy({ it.date }, { book.details[it.id]?.time }, { it.id })).map {
            val details = book.details[it.id]
            listOf(
                Cell.Day(it.date), details?.time?.let(Cell::Clock), words(it.direction.textId), words(it.kind.textId),
                amount(if (it.direction == Direction.EXPENSE) -it.amount else it.amount), words(book.currencyOf(it)),
                words(book.sourceNames[it.sourceId]), words(book.categoryNames[it.categoryId]), words(details?.notes),
                words(if (it.paid) R.string.paid else if (book.isSkipped(it)) R.string.skipped else R.string.unpaid),
                it.dueDate?.let(Cell::Day), words(details?.person), words(book.sourceNames[it.toSourceId]),
                it.arrived?.let(::amount), it.arrived?.let { _ -> words(book.currencyOf(it.toSourceId)) },
            )
        },
    )

    private fun accounts() = sheet(
        R.string.accounts, listOf(R.string.account, R.string.currency, R.string.starting_balance, R.string.balance),
        book.ledger.sources.map { listOf(words(book.sourceNames[it.id]), words(it.currency.ifEmpty { book.main }), amount(it.openingBalance), amount(book.ledger.balance(it.id))) },
    )

    private fun budgets() = sheet(
        R.string.budget_posts, listOf(R.string.name, R.string.spending_limit, R.string.currency, R.string.period, R.string.start_date, R.string.end_date),
        book.ledger.budgets.map {
            val cycle = when (it.cycle) {
                BudgetCycle.MONTHLY -> R.string.monthly
                BudgetCycle.YEARLY -> R.string.yearly
                BudgetCycle.ONCE -> R.string.once
            }
            listOf(words(book.budgetPostNames[it.id]), amount(it.limit), words(it.currency.ifEmpty { book.main }), words(cycle), Cell.Day(it.start), it.end?.let(Cell::Day))
        },
    )

    private fun sheet(@StringRes name: Int, columns: List<Int>, rows: List<List<Cell?>>) = Sheet(text(name), columns.map(text), rows)
    private fun amount(minor: Long) = Cell.Number(BigDecimal.valueOf(minor, decimals))
    private fun words(@StringRes id: Int) = Cell.Words(text(id))
    private fun words(text: String?): Cell? = text?.takeIf { it.isNotEmpty() }?.let(Cell::Words)
}
