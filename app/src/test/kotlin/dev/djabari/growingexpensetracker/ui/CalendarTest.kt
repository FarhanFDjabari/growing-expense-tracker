package dev.djabari.growingexpensetracker.ui

import dev.djabari.growingexpensetracker.ui.form.nextRange
import dev.djabari.growingexpensetracker.ui.form.weeksOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalendarTest {
    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun `every month has all its days below the right weekday`() {
        listOf(Locale.US to DayOfWeek.SUNDAY, Locale.GERMANY to DayOfWeek.MONDAY, Locale.forLanguageTag("ar-EG") to DayOfWeek.SATURDAY).forEach { (locale, first) ->
            generateSequence(YearMonth.of(2019, 1)) { it.plusMonths(1) }.take(12 * 12).forEach { month ->
                val weeks = weeksOf(month, locale)
                assertEquals(6, weeks.size)
                assertEquals((1..month.lengthOfMonth()).map(month::atDay), weeks.flatten().filterNotNull())
                weeks.forEach { week ->
                    assertEquals(7, week.size)
                    week.forEachIndexed { index, day -> assertTrue(day == null || day.dayOfWeek == first.plus(index.toLong()), "$locale $day") }
                }
            }
        }
    }

    @Test
    fun `two taps make a range in either direction, and the third starts again`() {
        val (early, late) = day("2026-12-15") to day("2026-12-24")
        assertEquals(early to null, nextRange(null, null, early))
        assertEquals(early to late, nextRange(early, null, late))
        assertEquals(early to late, nextRange(late, null, early))
        assertEquals(early to early, nextRange(early, null, early))
        assertEquals(late to null, nextRange(early, late, late))
    }
}
