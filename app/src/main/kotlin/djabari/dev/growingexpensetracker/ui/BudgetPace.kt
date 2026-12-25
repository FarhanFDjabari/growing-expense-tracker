package djabari.dev.growingexpensetracker.ui

import calculation.DateRange
import djabari.dev.growingexpensetracker.data.Book
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How a budget post is doing in the period [today] falls in, for its card and the widget. */
data class BudgetPace(
    val spent: Long,
    val limit: Long,
    val percent: Long,
    val period: DateRange,
    val today: LocalDate,
) {
    /** Below zero when over the limit. */
    val left: Long get() = limit - spent
    val isOver: Boolean get() = spent > limit
    val lastDay: LocalDate get() = period.endExclusive.minusDays(1)

    /** Including today. */
    val daysLeft: Int get() = ChronoUnit.DAYS.between(today, period.endExclusive).toInt()

    /** The middle of today as a part of the whole period, from 0 to 1. */
    val elapsed: Float
        get() = (ChronoUnit.DAYS.between(period.start, today) + 0.5f) / ChronoUnit.DAYS.between(period.start, period.endExclusive)

    /**
     * What can be spent each day until the period ends, rounded down, so following it never goes over the limit.
     * [whole] is one unit of the currency in minor units.
     */
    fun perDay(whole: Long): Long {
        val exact = left / daysLeft
        // Cents only matter if there is nothing else.
        return if (exact >= whole) exact / whole * whole else maxOf(exact, 0)
    }
}

/** Null if there is no such post or it isn't active [today]. */
fun Book.budgetPace(budgetPostId: Long, today: LocalDate): BudgetPace? {
    val post = ledger.budgets.find { it.id == budgetPostId } ?: return null
    val period = post.periodOn(today) ?: return null
    val spent = ledger.budgetSpent(post.id, period, settings?.countLoansInTotals == true)
    return BudgetPace(spent, post.limit, post.percentUsed(spent), period, today)
}
