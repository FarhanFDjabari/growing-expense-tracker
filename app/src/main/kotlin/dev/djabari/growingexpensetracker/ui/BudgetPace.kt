package dev.djabari.growingexpensetracker.ui

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.DateRange
import dev.djabari.growingexpensetracker.data.Book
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

    /** Not for a budget with its own dates that starts later or is over. */
    val isRunning: Boolean get() = today in period
    val hasEnded: Boolean get() = today >= period.endExclusive

    /** Including today. Before the period starts, all of it. */
    val daysLeft: Int get() = ChronoUnit.DAYS.between(maxOf(today, period.start), period.endExclusive).toInt().coerceAtLeast(0)

    /** The middle of today as a part of the whole period, from 0 to 1. */
    val elapsed: Float
        get() = (ChronoUnit.DAYS.between(period.start, today) + 0.5f) / ChronoUnit.DAYS.between(period.start, period.endExclusive)

    /**
     * What can be spent each day until the period ends, rounded down, so following it never goes over the limit.
     * [whole] is one unit of the currency in minor units.
     */
    fun perDay(whole: Long): Long {
        if (hasEnded) return 0
        val exact = left / daysLeft
        // Cents only matter if there is nothing else.
        return if (exact >= whole) exact / whole * whole else maxOf(exact, 0)
    }
}

/**
 * Null if there is no such post or it isn't active [today]. One with its own dates always has the same period, so it
 * can also be planned ahead, and looked at when it is over.
 */
fun Book.budgetPace(budgetPostId: Long, today: LocalDate): BudgetPace? {
    return budgetPace(ledger.budgets.find { it.id == budgetPostId } ?: return null, today)
}

fun Book.budgetPace(post: BudgetPost, today: LocalDate): BudgetPace? {
    val period = post.periodOn(today) ?: post.takeIf { it.cycle == BudgetCycle.ONCE }?.periodOn(post.start) ?: return null
    return budgetPace(post, period, today)
}

fun Book.budgetPace(post: BudgetPost, period: DateRange, today: LocalDate): BudgetPace {
    val spent = sum(post.currency) { it.budgetSpent(post.id, period, countLoans) }
    return BudgetPace(spent, post.limit, post.percentUsed(spent), period, today)
}
