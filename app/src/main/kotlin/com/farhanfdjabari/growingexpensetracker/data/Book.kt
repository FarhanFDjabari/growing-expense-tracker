package com.farhanfdjabari.growingexpensetracker.data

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
)

/** What the app keeps about a transaction besides the fields used for calculations. */
data class Details(
    val notes: String = "",
    /** The other person of a loan. */
    val person: String? = null,
    /** Only the newest transaction of a repeating series has it. */
    val repeat: Repeat? = null,
)

enum class RepeatEvery(internal val unit: ChronoUnit) {
    DAY(ChronoUnit.DAYS),
    WEEK(ChronoUnit.WEEKS),
    MONTH(ChronoUnit.MONTHS),
    YEAR(ChronoUnit.YEARS),
}

/**
 * When a transaction repeats. Dates are counted from [start], so a series that starts on the 31st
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
