package dev.djabari.growingexpensetracker.ui

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A chart may never say something else than the amount next to it. */
class SeriesTest {
    private fun day(text: String) = LocalDate.parse(text)
    private val today = day("2027-01-20")
    private val food = BudgetPost(1, 10_000, day("2026-11-15"), rule = CategoryRule.Only(setOf(1)))
    private fun spend(id: Long, amount: Long, date: String, category: Long? = 1, kind: Kind = Kind.DEFAULT) =
        Transaction(id, amount, Direction.EXPENSE, 1, day(date), kind, categoryId = category)

    private val book = Book(
        (
            Ledger.load(
                listOf(Source(1, 50_000)), listOf(1, 2), listOf(food),
                listOf(
                    spend(1, 500, "2026-12-15"), spend(2, 700, "2027-01-14"), spend(3, 900, "2027-01-15"), spend(4, 100, "2027-01-15"),
                    spend(5, 250, "2027-01-20"), spend(6, 9_999, "2027-01-16", category = 2), spend(7, 5_000, "2027-01-17", kind = Kind.LENT),
                    // Planned for later in the period.
                    spend(8, 60, "2027-02-01"),
                ),
            ) as Change.Accepted
            ).ledger,
    )

    @Test
    fun `the line of a budget goes up to today and ends at what was spent`() {
        val period = food.currentPeriod(today)
        assertEquals(DateRange(day("2027-01-15"), day("2027-02-15")), period)
        val counted = book.countedIn(food, period)
        assertEquals(book.ledger.budgetSpent(1, period), counted.sumOf { it.amount })
        assertEquals(listOf(1_000L, 1_000L, 1_000L, 1_000L, 1_000L, 1_250L), book.runningTotal(counted, period, today))
        val before = food.periodBefore(period)!!
        val all = book.runningTotal(book.countedIn(food, before), before, before.endExclusive)
        assertEquals(before.days, all.size)
        assertEquals(book.ledger.budgetSpent(1, before), all.last())
    }

    @Test
    fun `periods end where the budget starts and at today`() {
        val now = food.currentPeriod(today)
        assertNull(food.periodAfter(now, today))
        val before = food.periodBefore(now)!!
        assertEquals(now, food.periodAfter(before, today))
        assertEquals(3, food.periodsUntil(now, 6).size)
        assertEquals(listOf(before, now), food.periodsUntil(now, 2))
        // One that is over, one that comes later, and one with a single period.
        assertEquals(day("2026-12-15"), food.copy(end = day("2026-12-31")).currentPeriod(today).start)
        assertEquals(day("2027-05-01"), food.copy(start = day("2027-05-01")).currentPeriod(today).start)
        val once = BudgetPost(2, 1, day("2026-12-01"), day("2026-12-09"), BudgetCycle.ONCE)
        assertNull(once.periodBefore(once.currentPeriod(today)))
        assertNull(once.periodAfter(once.currentPeriod(today), today))
    }

    @Test
    fun `each month is the total of that month`() {
        val filter = TransactionFilter(direction = Direction.EXPENSE, categoryId = 1, onlyCounted = true, from = today, until = today)
        val months = book.monthTotals(filter, today)
        assertEquals(6, months.size)
        assertEquals(listOf(YearMonth.of(2026, 11) to 0L, YearMonth.of(2026, 12) to 500L, YearMonth.of(2027, 1) to 1_950L), months.takeLast(3))
    }

    @Test
    fun `the balance line starts six months ago and ends at the balance of today`() {
        val points = book.balancePoints(1, today)
        assertEquals(day("2026-08-01") to 50_000L, points.first().let { it.date to it.amount })
        assertEquals(today to book.ledger.balance(1) + 60, points.last().let { it.date to it.amount })
        // On the first day there is still a line to draw.
        assertEquals(2, book.balancePoints(1, day("2027-01-01"), count = 2).size)
    }
}
