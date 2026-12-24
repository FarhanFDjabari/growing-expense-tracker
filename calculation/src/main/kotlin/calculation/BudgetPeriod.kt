package calculation

import java.time.LocalDate
import java.time.YearMonth

/** A monthly budget period. [endExclusive] is the first day of the next one. */
public data class BudgetPeriod(val start: LocalDate, val endExclusive: LocalDate) {
    public operator fun contains(date: LocalDate): Boolean = date >= start && date < endExclusive

    public companion object {
        /**
         * The period [date] falls in when budgets restart on [startDay] of each month.
         * Months without that day restart on their last day.
         */
        public fun containing(date: LocalDate, startDay: Int): BudgetPeriod {
            require(startDay in 1..31) { "startDay must be 1..31, was $startDay" }
            val month = YearMonth.from(date)
            val startMonth = if (date >= month.restartDate(startDay)) month else month.minusMonths(1)
            return BudgetPeriod(startMonth.restartDate(startDay), startMonth.plusMonths(1).restartDate(startDay))
        }

        private fun YearMonth.restartDate(startDay: Int) = atDay(minOf(startDay, lengthOfMonth()))
    }
}
