package dev.djabari.growingexpensetracker.data

import calculation.Direction
import calculation.Kind
import calculation.Ledger
import java.time.LocalDate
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
) {
    /** Repeats add themselves, so they say nothing about what the user does next. */
    private val enteredNewestFirst get() = ledger.transactions.filter { details[it.id]?.series == null }.sortedByDescending { it.id }

    /** The source of the newest transaction the user entered. Without any, the only source, or null if there are several. */
    fun usualSource(): Long? = enteredNewestFirst.firstOrNull()?.sourceId ?: ledger.sources.singleOrNull()?.id

    /** The budget post last used with this category, if it still accepts it and is active [today]. */
    fun usualBudget(categoryId: Long, today: LocalDate): Long? {
        val last = enteredNewestFirst.find { it.categoryId == categoryId && it.direction == Direction.EXPENSE }?.budgetPostId
        return ledger.budgets.find { it.id == last && it.rule.accepts(categoryId) && it.periodOn(today) != null }?.id
    }

    /** Categories of the last 100 transactions in this direction, the most used first. */
    fun categoriesByUse(direction: Direction): List<Long> = enteredNewestFirst.filter { it.direction == direction }
        .take(100).mapNotNull { it.categoryId }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.map { it.first }

    /** Whether [id] can be deleted while its series goes on. For a subscription that means skipping one bill. */
    fun canKeepRepeating(id: Long): Boolean =
        successorOf(id) != null || (details[id]?.repeat != null && ledger.transactions.any { it.id == id && it.kind == Kind.SUBSCRIPTION })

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
    /** ISO code, such as USD. Can't be changed, because every stored amount depends on it. */
    val currency: String,
    /** How many decimals an amount has. The smallest unit of USD is a cent, so 2. Never fewer than [LEAST_DECIMALS]. */
    val decimals: Int,
    /** Whether lent, borrowed and repaid money counts in income, spending and budgets. */
    val countLoansInTotals: Boolean = false,
) {
    companion object {
        /**
         * Whatever the phone says about the currency. Android's list changes: it gave IDR 2 decimals for years, and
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
)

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

    companion object {
        /** For a series whose first transaction is on [date]. */
        fun startingOn(date: LocalDate, every: RepeatEvery): Repeat = Repeat(every, date, date).afterNext()
    }
}
