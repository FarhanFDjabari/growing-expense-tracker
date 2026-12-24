package com.farhanfdjabari.growingexpensetracker.data

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RepeatTest {
    private fun dates(start: String, every: RepeatEvery, count: Int): List<String> =
        generateSequence(Repeat.startingOn(LocalDate.parse(start), every)) { it.afterNext() }
            .take(count).map { it.next.toString() }.toList()

    @Test
    fun `monthly from the 31st uses the last day of short months, then returns to the 31st`() {
        assertEquals(
            listOf("2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"),
            dates("2027-01-31", RepeatEvery.MONTH, 4),
        )
    }

    @Test
    fun `yearly from a leap day returns to the leap day`() {
        assertEquals(
            listOf("2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
            dates("2028-02-29", RepeatEvery.YEAR, 4),
        )
    }

    @Test
    fun `daily and weekly`() {
        assertEquals(listOf("2026-12-31", "2027-01-01"), dates("2026-12-30", RepeatEvery.DAY, 2))
        assertEquals(listOf("2026-12-31", "2027-01-07"), dates("2026-12-24", RepeatEvery.WEEK, 2))
    }
}
