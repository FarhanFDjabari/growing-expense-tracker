package dev.djabari.growingexpensetracker.ui

import calculation.BudgetPost
import calculation.DateRange
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.sumOrNull
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// The numbers behind the charts of the detail screens. All of them come from what the Ledger counts, so the last point
// or the sum of a chart is the same amount as the one next to it.

/** Whether totals of income and spending count loans. */
internal val Book.countLoans: Boolean get() = settings?.countLoansInTotals == true

/** The expenses in [range] that a budget counts. */
fun Book.countedIn(post: BudgetPost, range: DateRange): List<Transaction> =
    ledger.transactions.filter { it.date in range && it.direction == Direction.EXPENSE && post.takes(it) && ledger.counts(it, countLoans) }

/** What was spent up to the end of each day of [range], but not after [until], [into] one currency. */
fun Book.runningTotal(expenses: List<Transaction>, range: DateRange, until: LocalDate, into: String = main): List<Long> {
    val byDay = expenses.groupBy { it.date }
    // Converted anew each day instead of adding up rounded amounts, so the last day is exactly the total.
    val sums = mutableMapOf<String, Long>()
    return generateSequence(range.start) { it.plusDays(1) }.takeWhile { it in range && it <= until }.map { day ->
        byDay[day].orEmpty().forEach { sums.merge(currencyOf(it), it.amount, Long::plus) }
        sums.entries.sumOf { (currency, sum) -> rates.convert(sum, currency, into) ?: 0 }
    }.toList()
}

val DateRange.days: Int get() = ChronoUnit.DAYS.between(start, endExclusive).toInt()

/** The period a budget is in, or the closest one it had or will have. */
fun BudgetPost.currentPeriod(today: LocalDate): DateRange =
    checkNotNull(periodOn(maxOf(start, end?.let { minOf(it, today) } ?: today)))

/** Null if the budget didn't exist yet. */
fun BudgetPost.periodBefore(period: DateRange): DateRange? = periodOn(period.start.minusDays(1)).takeIf { it != period }

/** Null for what hasn't started. */
fun BudgetPost.periodAfter(period: DateRange, today: LocalDate): DateRange? =
    if (period.endExclusive > today) null else periodOn(period.endExclusive).takeIf { it != period }

/** Up to [count] periods, the last one being [last]. */
fun BudgetPost.periodsUntil(last: DateRange, count: Int): List<DateRange> = generateSequence(last, ::periodBefore).take(count).toList().reversed()

/**
 * What [filter] adds up to in each month since the first, whatever dates it has itself. At least [least] months, and
 * at most 5 years.
 */
fun Book.monthTotals(filter: TransactionFilter, today: LocalDate, least: Int = 6): List<Pair<YearMonth, Long>> {
    val byMonth = filter.copy(period = Period.ALL_TIME, from = null, until = null, limit = null)
        .apply(this, today).groupBy { YearMonth.from(it.date) }
    val now = YearMonth.from(today)
    val count = (byMonth.keys.minOrNull()?.until(now, ChronoUnit.MONTHS)?.toInt() ?: 0).plus(1).coerceIn(least, 60)
    return (count - 1L downTo 0L).map { back -> now.minusMonths(back).let { month -> month to abs(sumOrNull(byMonth[month].orEmpty(), filter.currency(this)) ?: 0) } }
}

/** The balance of a source on up to [count] evenly spread days of the last 6 months. */
fun Book.balancePoints(source: Long, today: LocalDate, count: Int = 60): List<NetWorthPoint> {
    val start = today.withDayOfMonth(1).minusMonths(5)
    val days = ChronoUnit.DAYS.between(start, today)
    val steps = minOf(days, count - 1L).coerceAtLeast(1)
    return (0..steps).map { start.plusDays(days * it / steps) }.map { NetWorthPoint(it, ledger.balanceOn(source, it)) }
}
