package dev.djabari.growingexpensetracker.spec

import calculation.DateRange
import java.io.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What time something is about: one of the [period]s, or from the first to the last day the user chose. */
data class Span(val period: Period = Period.ALL_TIME, val from: LocalDate? = null, val until: LocalDate? = null) : Serializable {
    val isAllTime: Boolean get() = !isChosen && period == Period.ALL_TIME
    /** Whether it has dates of its own. */
    val isChosen: Boolean get() = from != null && until != null

    /** Null means no limit. */
    fun range(today: LocalDate): DateRange? = if (from != null && until != null) DateRange(from, until.plusDays(1)) else period.range(today)

    /** The part of it that has passed, today included. Null without a limit, or if it hasn't started. */
    fun passed(today: LocalDate): DateRange? = range(today)?.let { all ->
        DateRange(all.start, minOf(all.endExclusive, today.plusDays(1))).takeIf { it.start < it.endExclusive }
    }

    /**
     * What to compare it with: as many days of the period before as have passed of this one, so half a month isn't
     * compared with a whole one. Null without a limit.
     */
    fun before(today: LocalDate): DateRange? {
        val passed = passed(today) ?: return null
        val all = range(today)!!
        val days = ChronoUnit.DAYS.between(passed.start, passed.endExclusive)
        val start = when {
            isChosen || period == Period.LAST_7_DAYS -> all.start.minusDays(ChronoUnit.DAYS.between(all.start, all.endExclusive))
            period == Period.LAST_6_MONTHS -> all.start.minusMonths(6)
            period == Period.THIS_YEAR -> all.start.minusYears(1)
            else -> all.start.minusMonths(1)
        }
        // All of it, if this one is over. February has fewer days than March, but is still all of it.
        return DateRange(start, if (passed.endExclusive == all.endExclusive) all.start else minOf(start.plusDays(days), all.start))
    }
}

val TransactionFilter.span: Span get() = Span(period, from, until)

fun TransactionFilter.within(span: Span): TransactionFilter = copy(period = span.period, from = span.from, until = span.until)
