package djabari.dev.growingexpensetracker.ui

import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.Details
import djabari.dev.growingexpensetracker.data.Repeat
import djabari.dev.growingexpensetracker.data.RepeatEvery
import djabari.dev.growingexpensetracker.data.Settings
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class BudgetPaceTest {
    private val money = Money(Settings("USD", 2), Locale.US)
    private val june = DateRange(LocalDate.parse("2026-06-01"), LocalDate.parse("2026-07-01"))
    private fun day(day: Int) = LocalDate.of(2026, 6, day)

    @Test
    fun `what is left is spread over the days that are left, today included`() {
        assertEquals(30, june.daysLeftOn(day(1)))
        assertEquals(1, june.daysLeftOn(day(30)))
        // $100 for 7 days is $14.28, shown as $14.
        assertEquals(1400, perDay(10_000, june, day(24), money))
        assertEquals(10_000, perDay(10_000, june, day(30), money))
        // Less than a dollar a day keeps its cents.
        assertEquals(50, perDay(350, june, day(24), money))
        assertEquals(0, perDay(-500, june, day(24), money))
    }

    @Test
    fun `today is on the scale of the period`() {
        assertEquals(0.5f / 30, june.elapsedOn(day(1)))
        assertEquals(29.5f / 30, june.elapsedOn(day(30)))
    }

    @Test
    fun `open subscriptions are added up for a year`() {
        val today = day(1)
        fun bill(id: Long, amount: Long, paid: Boolean = false) =
            Transaction(id, amount, Direction.EXPENSE, 1, today, Kind.SUBSCRIPTION, dueDate = today, paid = paid)
        val bills = listOf(bill(1, 1000), bill(2, 5000), bill(3, 1000, paid = true), bill(4, 700))
        val book = Book(
            (Ledger.load(listOf(Source(1, 0)), emptyList(), emptyList(), bills) as Change.Accepted).ledger,
            details = mapOf(
                1L to Details(repeat = Repeat.startingOn(today, RepeatEvery.MONTH)),
                2L to Details(repeat = Repeat.startingOn(today, RepeatEvery.YEAR)),
                // Without a schedule it is only one bill.
                4L to Details(),
            ),
        )
        assertEquals(17_000, yearlySubscriptions(book))
    }
}
