package dev.djabari.growingexpensetracker.spec

import calculation.BudgetPost
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import java.io.Serializable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/** The periods a component can show, as in SPEC_FORMAT.md. */
enum class Period {
    LAST_7_DAYS, THIS_MONTH, LAST_MONTH, LAST_6_MONTHS, THIS_YEAR, ALL_TIME;

    /** Null means no limit. [LAST_7_DAYS] includes today, and [LAST_6_MONTHS] includes this month. */
    fun range(today: LocalDate): DateRange? {
        val month = today.withDayOfMonth(1)
        val year = today.withDayOfYear(1)
        return when (this) {
            LAST_7_DAYS -> DateRange(today.minusDays(6), today.plusDays(1))
            THIS_MONTH -> DateRange(month, month.plusMonths(1))
            LAST_MONTH -> DateRange(month.minusMonths(1), month)
            LAST_6_MONTHS -> DateRange(month.minusMonths(5), month.plusMonths(1))
            THIS_YEAR -> DateRange(year, year.plusYears(1))
            ALL_TIME -> null
        }
    }
}

/** Which transactions a list shows. Null means all. */
data class TransactionFilter(
    val period: Period = Period.ALL_TIME,
    val direction: Direction? = null,
    val kind: Kind? = null,
    /** Also matches transfers into this source. */
    val sourceId: Long? = null,
    val budgetPostId: Long? = null,
    /** [UNCATEGORIZED] is what has none. */
    val categoryId: Long? = null,
    val limit: Int? = null,
    /** The first and last day. They replace [period] for what has dates of its own, such as a budget. */
    val from: LocalDate? = null,
    val until: LocalDate? = null,
    /** Only what the totals of income and spending count, so a list adds up to the total it explains. */
    val onlyCounted: Boolean = false,
    /** Whether those totals count loans. */
    val countLoans: Boolean = false,
    /** Only bills that aren't paid yet, by when they are due. */
    val unpaid: Boolean = false,
    /** Words that all have to be in the notes or a name, or the start of an amount. */
    val search: String = "",
) : Serializable {
    /** The same transactions as a list shows them: what is still to pay apart from what has happened. */
    fun listing(book: Book, today: LocalDate): Listing =
        Listing(if (unpaid || onlyCounted) emptyList() else copy(unpaid = true, limit = null).apply(book, today), days(book, today), currency(book))

    /** What the transactions are added up in: that of the source or budget they are about, or else the main one. */
    fun currency(book: Book): String = if (sourceId != null) book.currencyOf(sourceId) else book.ledger.budgets.find { it.id == budgetPostId }?.currency ?: book.main

    /** What has happened, by day, and what was skipped. With [unpaid], what is still to pay, by the day it is due. */
    fun days(book: Book, today: LocalDate): List<Day> {
        val all = copy(limit = null).apply(book, today).filter { unpaid || !book.isOpen(it) }
        val currency = currency(book)
        val shown = if (limit == null) all else all.take(limit)
        // The limit may end in the middle of a day.
        val incomplete = all.getOrNull(shown.size)?.listedOn
        return shown.groupBy { it.listedOn }.map { (date, transactions) ->
            Day(date, transactions, if (date == incomplete) null else book.sumOrNull(transactions, currency))
        }
    }

    /** Everything the budget counts from its first to its last day, and bills it will count once they are paid. */
    private fun BudgetPost.lists(it: Transaction): Boolean =
        it.direction == Direction.EXPENSE && it.kind != Kind.CORRECTION && takes(it) && it.date >= start && end.let { last -> last == null || it.date <= last }

    /** Transfers never have one, so there is nothing missing. */
    private val Transaction.hasNoCategory get() = categoryId == null && direction != Direction.TRANSFER

    private val Transaction.listedOn: LocalDate get() = if (unpaid) dueDate ?: date else date

    /** Newest first. */
    fun apply(book: Book, today: LocalDate): List<Transaction> {
        val ledger = book.ledger
        val words = search.lowercase().split(' ').filter { it.isNotBlank() }
        val range = if (from != null && until != null) DateRange(from, until.plusDays(1)) else period.range(today)
        val budget = ledger.budgets.find { it.id == budgetPostId }
        return ledger.transactions
            .filter {
                (range == null || it.listedOn in range) &&
                    (direction == null || it.direction == direction) &&
                    (kind == null || it.kind == kind) &&
                    (sourceId == null || it.sourceId == sourceId || it.toSourceId == sourceId) &&
                    (budgetPostId == null || budget?.lists(it) == true) &&
                    (categoryId == null || it.categoryId == categoryId || (categoryId == UNCATEGORIZED && it.hasNoCategory)) &&
                    (!unpaid || book.isOpen(it)) &&
                    (!onlyCounted || ledger.counts(it, countLoans)) &&
                    (words.isEmpty() || book.matches(it, words))
            }
            // What has to be paid first is what matters about a bill.
            .sortedWith(if (unpaid) compareBy({ it.listedOn }, { it.id }) else compareByDescending<Transaction> { it.date }
                // Without a time it could have been any, so it goes below those of the same day that have one.
                .thenByDescending { book.details[it.id]?.time ?: LocalTime.MIN }.thenByDescending { it.id })
            .let { if (limit == null) it else it.take(limit) }
    }

    companion object {
        /** Real IDs start at 1. */
        const val UNCATEGORIZED = 0L
    }
}

private fun Book.matches(transaction: Transaction, words: List<String>): Boolean {
    val details = details[transaction.id]
    val texts = listOfNotNull(
        details?.notes, details?.person, categoryNames[transaction.categoryId], sourceNames[transaction.sourceId], sourceNames[transaction.toSourceId],
    )
    return words.all { word -> texts.any { it.contains(word, ignoreCase = true) } || isAmount(word, transaction.amount) || transaction.arrived?.let { isAmount(word, it) } == true }
}

/** With or without separators, and without having to type the decimals: 45 and 45.000 both find 45,000.50. */
private fun Book.isAmount(word: String, amount: Long): Boolean {
    if (!word.first().isDigit() || word.any { !it.isDigit() && it != '.' && it != ',' }) return false
    val digits = word.filter { it.isDigit() }
    val decimals = settings?.decimals ?: 0
    val whole = "${amount / BigDecimal.TEN.pow(decimals).toLong()}"
    // What follows the last separator are only cents if there are as many digits as cents have. Otherwise it is a thousand.
    val hasCents = decimals > 0 && word.any { !it.isDigit() } && word.takeLastWhile { it.isDigit() }.length == decimals
    return whole.startsWith(digits) || (hasCents && "$amount" == digits)
}

/** [upcoming] are bills that aren't paid yet, by when they are due. They are never among the [days], because nothing has happened yet. */
class Listing(
    val upcoming: List<Transaction>, val days: List<Day>,
    /** Of the totals. */
    val currency: String,
)

/** The [transactions] of one day in a list. [total] is null if there is nothing to add up, or if some of the day isn't in the list. */
class Day(val date: LocalDate, val transactions: List<Transaction>, val total: Long?)

/** What came in minus what went out. Like in the rows, transfers have no sign, and unpaid bills haven't happened yet. */
fun Book.sumOrNull(transactions: List<Transaction>, into: String = main): Long? =
    transactions.filter { it.paid && it.direction != Direction.TRANSFER }.takeIf { it.isNotEmpty() }
        ?.let { some -> sumOf(some, into) { if (it.direction == Direction.INCOME) it.amount else -it.amount } }
