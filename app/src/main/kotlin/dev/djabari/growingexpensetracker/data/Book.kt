package dev.djabari.growingexpensetracker.data

import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Transaction
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Everything the app has stored: the [ledger] for all numbers, and the texts and schedules it doesn't know. */
data class Book(
    val ledger: Ledger = Ledger.EMPTY,
    val sourceNames: Map<Long, String> = emptyMap(),
    val categoryNames: Map<Long, String> = emptyMap(),
    val budgetPostNames: Map<Long, String> = emptyMap(),
    /** By transaction id. */
    val details: Map<Long, Details> = emptyMap(),
    /** Null until the user has chosen a currency. */
    val settings: Settings? = null,
    val rates: Rates = Rates(),
) {
    // ---------- Currencies ----------

    /** What everything is added up in. */
    val main: String get() = settings?.currency.orEmpty()

    private val currencyOf: Map<Long, String> by lazy { ledger.sources.associate { it.id to it.currency } }

    /** Of a source, and so of its transactions. */
    fun currencyOf(source: Long?): String = currencyOf[source] ?: main
    fun currencyOf(transaction: Transaction): String = currencyOf(transaction.sourceId)

    /** What the user did before with the same words. */
    internal val pastNotes by lazy { PastNotes(ledger.transactions, details) }

    /** All that are in use, [main] first. */
    val currencies: List<String> by lazy { (listOf(main) + ledger.sources.map { it.currency } + ledger.budgets.map { it.currency }).filter { it.isNotEmpty() }.distinct() }

    /** Those whose amounts are missing in totals, because there is no rate for them. */
    val withoutRate: List<String> get() = currencies.filter { rates.rate(it, main) == null }

    /**
     * [number] in every currency, then converted [into] one and added up. So nothing is rounded more than once, and with a
     * single currency not at all.
     */
    fun sum(into: String = main, number: (Ledger) -> Long): Long =
        ledger.byCurrency.entries.fold(0L) { sum, (currency, part) -> Math.addExact(sum, converted(number(part), currency, into)) }

    /** The same for a number per category. */
    fun sums(into: String = main, numbers: (Ledger) -> Map<Long?, Long>): Map<Long?, Long> = ledger.byCurrency.entries
        .flatMap { (currency, part) -> numbers(part).map { (key, amount) -> key to converted(amount, currency, into) } }
        .groupBy({ it.first }, { it.second }).mapValues { (_, amounts) -> amounts.sum() }.filterValues { it != 0L }

    /** What [amount] of each of these transactions adds up to. */
    fun sumOf(transactions: Iterable<Transaction>, into: String = main, amount: (Transaction) -> Long = { it.amount }): Long =
        transactions.groupBy(::currencyOf).entries.sumOf { (currency, some) -> converted(some.sumOf(amount), currency, into) }

    /** 0 without a rate. [withoutRate] says so. */
    private fun converted(amount: Long, from: String, into: String): Long = rates.convert(amount, from, into) ?: 0

    // ---------- Bills ----------

    fun isSkipped(transaction: Transaction): Boolean = details[transaction.id]?.skipped == true

    /** Whether it still has to be paid. Not being paid isn't enough: it may have been skipped. */
    fun isOpen(transaction: Transaction): Boolean = !transaction.paid && !isSkipped(transaction)

    val openBills: List<Transaction> by lazy { ledger.transactions.filter(::isOpen) }

    // ---------- What the user does most ----------

    /** Repeats add themselves, so they say nothing about what the user does next. */
    private val enteredNewestFirst get() = ledger.transactions.filter { details[it.id]?.series == null && !isSkipped(it) }.sortedByDescending { it.id }

    /** The source of the newest transaction the user entered. Without any, the only source, or null if there are several. */
    fun usualSource(): Long? = enteredNewestFirst.firstOrNull()?.sourceId ?: ledger.sources.singleOrNull()?.id

    /** Budgets the user fills by choosing them for an expense. All others count by category on their own. */
    val chosenBudgets: List<BudgetPost> get() = ledger.budgets.filter { it.rule == CategoryRule.Chosen }

    /** Categories of the last 100 transactions in this direction, the most used first. */
    fun categoriesByUse(direction: Direction): List<Long> = enteredNewestFirst.filter { it.direction == direction }
        .take(100).mapNotNull { it.categoryId }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.map { it.first }

    /** Whether [id] can be deleted while its series goes on. For a subscription that means skipping one bill. */
    fun canKeepRepeating(id: Long): Boolean =
        successorOf(id) != null || (details[id]?.repeat != null && ledger.transactions.any { it.id == id && it.kind == Kind.SUBSCRIPTION })

    /**
     * What can be left out of the series of [id] while it goes on: an open subscription bill, or the next date of a
     * repeating transaction, which has nothing to pay until then. Null for anything without a schedule.
     */
    fun skip(id: Long): Skip? {
        val repeat = details[id]?.repeat ?: return null
        val transaction = ledger.transactions.find { it.id == id } ?: return null
        return when {
            transaction.kind == Kind.SUBSCRIPTION && isOpen(transaction) -> Skip(transaction.dueDate!!, repeat.next)
            transaction.kind == Kind.REPEATING -> Skip(repeat.next, repeat.afterNext().next)
            else -> null
        }
    }

    /** Whether the series of [id] goes on with another transaction. Giving [id] a schedule would start a second one next to it. */
    fun goesOnElsewhere(id: Long): Boolean {
        val series = details[id]?.series ?: id
        return details.any { (other, it) -> other != id && it.repeat != null && (it.series ?: other) == series }
    }

    /** The transaction that would carry on the series if [id] were deleted. Null if [id] has no schedule or is alone. */
    fun successorOf(id: Long): Long? {
        val deleted = details[id]?.takeIf { it.repeat != null } ?: return null
        if (ledger.transactions.none { it.id == id && it.kind == Kind.REPEATING }) return null
        val series = deleted.series ?: id
        return ledger.transactions
            .filter { it.id != id && it.kind == Kind.REPEATING && (details[it.id]?.series ?: it.id) == series }
            .maxWithOrNull(compareBy({ it.date }, { it.id }))?.id
    }
}

data class Settings(
    /** ISO code, such as USD. What everything is added up in, and what a new source or budget starts with. Changing it changes no amount. */
    val currency: String,
    /** How many decimals an amount has, in every currency. The smallest unit of USD is a cent, so 2. The user can change it. */
    val decimals: Int,
    /** Whether lent, borrowed and repaid money counts in income, spending and budgets. */
    val countLoansInTotals: Boolean = false,
) {
    companion object {
        /** What the user can choose from. */
        val DECIMALS = 0..4

        /**
         * What a new currency has at least, whatever the phone says about the currency. Android's list changes: it gave IDR 2 decimals for years, and
         * newer versions give it none, although banks still count them. Without them a balance could never be exact.
         */
        const val LEAST_DECIMALS = 2
    }
}

/** What the app keeps about a transaction besides the fields used for calculations. */
data class Details(
    val notes: String = "",
    /** The other person of a loan. */
    val person: String? = null,
    /** Only the newest transaction of a series has it. For a subscription that is the unpaid bill. */
    val repeat: Repeat? = null,
    /** The first transaction of the series, for copies. Null for the first one itself. */
    val series: Long? = null,
    /** When it was, to the minute. Null if nobody knows, such as for something entered days later. It changes no number. */
    val time: LocalTime? = null,
    /** An unpaid bill that nobody has to pay any more. It stays in the history, and like every unpaid bill it counts nowhere. */
    val skipped: Boolean = false,
    /** Pictures and PDFs. They belong to this transaction, never to the next one of its series. */
    val attachments: List<Attachment> = emptyList(),
)

/** Without seconds, which nobody enters. */
fun timeNow(): LocalTime = LocalTime.now().truncatedTo(ChronoUnit.MINUTES)

/** [date] is left out, and the series goes on at [next]. Serializable, so an open question survives turning the phone. */
data class Skip(val date: LocalDate, val next: LocalDate) : Serializable

enum class RepeatEvery(internal val unit: ChronoUnit) {
    DAY(ChronoUnit.DAYS),
    WEEK(ChronoUnit.WEEKS),
    MONTH(ChronoUnit.MONTHS),
    YEAR(ChronoUnit.YEARS),
}

/**
 * When a transaction repeats, by its date, or for a subscription by its due date. Dates are counted from [start], so a series that starts on the 31st
 * uses the last day of a shorter month and then returns to the 31st.
 */
data class Repeat(val every: RepeatEvery, val start: LocalDate, val next: LocalDate) {
    internal fun afterNext(): Repeat {
        var count = every.unit.between(start, next)
        while (start.plus(count, every.unit) <= next) count++
        return copy(next = start.plus(count, every.unit))
    }

    /** False for a series from long ago, as only a prepared file has it. Adding every missed one would freeze the app, and again at every start. */
    internal fun canCatchUp(today: LocalDate): Boolean = every.unit.between(next, today) <= TEN_YEARS_OF_DAYS

    companion object {
        private const val TEN_YEARS_OF_DAYS = 3_660

        /** For a series whose first transaction is on [date]. */
        fun startingOn(date: LocalDate, every: RepeatEvery): Repeat = Repeat(every, date, date).afterNext()
    }
}
