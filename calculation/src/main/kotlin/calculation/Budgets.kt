package calculation

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Dates from [start] up to, but not including, [endExclusive]. */
public data class DateRange(val start: LocalDate, val endExclusive: LocalDate) {
    public operator fun contains(date: LocalDate): Boolean = date >= start && date < endExclusive
}

/** Which expenses a budget post counts. Uncategorized expenses have a null category. */
public sealed interface CategoryRule {
    public data object Every : CategoryRule
    public data class Only(val categoryIds: Set<Long>) : CategoryRule
    public data class Except(val categoryIds: Set<Long>) : CategoryRule

    /** Only expenses the user chose the post for, whatever their category. */
    public data object Chosen : CategoryRule

    /** By category alone, so never for [Chosen]. */
    public fun accepts(categoryId: Long?): Boolean = when (this) {
        Every -> true
        is Only -> categoryId in categoryIds
        is Except -> categoryId !in categoryIds
        Chosen -> false
    }

    public val mentioned: Set<Long>
        get() = when (this) {
            Every, Chosen -> emptySet()
            is Only -> categoryIds
            is Except -> categoryIds
        }
}

public enum class BudgetCycle(internal val months: Long) {
    MONTHLY(1),
    YEARLY(12),

    /** One period from the start to the end date, such as a holiday. It needs an end date. */
    ONCE(0),
}

public data class BudgetPost(
    val id: Long,
    val limit: Long,
    val start: LocalDate,
    /** The last day the post is active. Null means it never ends. */
    val end: LocalDate? = null,
    val cycle: BudgetCycle = BudgetCycle.MONTHLY,
    val rule: CategoryRule = CategoryRule.Every,
    /** Of the [limit]. Expenses in another one have to be converted before they are compared with it. */
    val currency: String = "",
    /** Only what is paid from these sources counts. Null means all of them. */
    val sourceIds: Set<Long>? = null,
) {
    /** Whether the post counts this transaction, if its date is right. Several posts can count the same expense. */
    public fun takes(transaction: Transaction): Boolean =
        id !in transaction.outsideBudgets &&
            (sourceIds == null || transaction.sourceId in sourceIds) &&
            (if (rule == CategoryRule.Chosen) transaction.budgetPostId == id else rule.accepts(transaction.categoryId))

    /**
     * The period [date] falls in, or null if the post isn't active then. Spending restarts
     * from zero in each period. Periods are always counted from [start]: if a month is too
     * short the period starts on its last day, and the next one returns to the original day.
     */
    public fun periodOn(date: LocalDate): DateRange? {
        if (date < start || (end != null && date > end)) return null
        if (cycle == BudgetCycle.ONCE) return end?.let { DateRange(start, it.plusDays(1)) }
        var index = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(date)) / cycle.months
        if (date < periodStart(index)) index--
        val next = periodStart(index + 1)
        return DateRange(periodStart(index), if (end != null) minOf(next, end.plusDays(1)) else next)
    }

    // plusMonths already falls back to the last day of a short month.
    private fun periodStart(index: Long): LocalDate = start.plusMonths(index * cycle.months)

    /** Whole percent of the limit, rounded down, so 100 means the limit is really reached. */
    public fun percentUsed(spent: Long): Long = spent / limit * 100 + spent % limit * 100 / limit
}
