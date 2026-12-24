package com.farhanfdjabari.growingexpensetracker.ui

import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Transaction
import java.io.Serializable
import java.time.LocalDate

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
    val categoryId: Long? = null,
    val limit: Int? = null,
) : Serializable {
    /** Newest first. */
    fun apply(ledger: Ledger, today: LocalDate): List<Transaction> {
        val range = period.range(today)
        return ledger.transactions
            .filter {
                (range == null || it.date in range) &&
                    (direction == null || it.direction == direction) &&
                    (kind == null || it.kind == kind) &&
                    (sourceId == null || it.sourceId == sourceId || it.toSourceId == sourceId) &&
                    (budgetPostId == null || it.budgetPostId == budgetPostId) &&
                    (categoryId == null || it.categoryId == categoryId)
            }
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id })
            .let { if (limit == null) it else it.take(limit) }
    }
}
