package dev.djabari.growingexpensetracker.ui

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class BudgetPaceTest {
    private val june = DateRange(LocalDate.parse("2026-06-01"), LocalDate.parse("2026-07-01"))
    private fun day(day: Int) = LocalDate.of(2026, 6, day)
    private fun pace(day: Int, left: Long) = BudgetPace(spent = 20_000 - left, limit = 20_000, percent = 0, june, day(day))

    @Test
    fun `what is left is spread over the days that are left, today included`() {
        assertEquals(30, pace(1, 0).daysLeft)
        assertEquals(1, pace(30, 0).daysLeft)
        // $100 for 7 days is $14.28, shown as $14.
        assertEquals(1400, pace(24, 10_000).perDay(100))
        assertEquals(10_000, pace(30, 10_000).perDay(100))
        // Less than a dollar a day keeps its cents.
        assertEquals(50, pace(24, 350).perDay(100))
        assertEquals(0, pace(24, -500).perDay(100))
    }

    @Test
    fun `today is on the scale of the period`() {
        assertEquals(0.5f / 30, pace(1, 0).elapsed)
        assertEquals(29.5f / 30, pace(30, 0).elapsed)
    }

    @Test
    fun `a budget with its own dates can be seen before and after them`() {
        val trip = BudgetPost(1, 10_000, day(10), day(19), BudgetCycle.ONCE)
        // Recorded before the budget was made.
        val food = Transaction(1, 4_000, Direction.EXPENSE, 1, day(12))
        val book = Book((Ledger.load(listOf(Source(1, 0)), emptyList(), listOf(trip), listOf(food)) as Change.Accepted).ledger)
        val paces = listOf(5, 15, 25).map { book.budgetPace(1, day(it))!! }
        assertEquals(listOf(6_000L, 6_000L, 6_000L), paces.map { it.left })
        assertEquals(listOf(false, true, false), paces.map { it.isRunning })
        assertEquals(listOf(false, false, true), paces.map { it.hasEnded })
        assertEquals(listOf(10, 5, 0), paces.map { it.daysLeft })
        assertEquals(listOf(600L, 1_200L, 0L), paces.map { it.perDay(100) })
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
