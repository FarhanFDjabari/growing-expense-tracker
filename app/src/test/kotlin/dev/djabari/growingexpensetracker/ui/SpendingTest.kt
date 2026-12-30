package dev.djabari.growingexpensetracker.ui

import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.span
import dev.djabari.growingexpensetracker.spec.within
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpendingTest {
    private fun date(text: String) = LocalDate.parse(text)
    private val today = date("2027-03-10")
    private fun expense(id: Long, amount: Long, day: String, category: Long? = 1) = Transaction(id, amount, Direction.EXPENSE, 1, date(day), categoryId = category)
    private fun book(vararg transactions: Transaction) =
        Book((Ledger.load(listOf(Source(1, 0)), listOf(1, 2), emptyList(), transactions.toList()) as Change.Accepted).ledger)
    private fun range(first: String, last: String) = DateRange(date(first), date(last).plusDays(1))

    @Test
    fun `a period is compared with as many days of the one before`() {
        fun before(period: Period) = Span(period).before(today)
        assertEquals(range("2027-02-01", "2027-02-10"), before(Period.THIS_MONTH))
        assertEquals(range("2027-02-25", "2027-03-03"), before(Period.LAST_7_DAYS))
        assertEquals(range("2026-01-01", "2026-03-10"), before(Period.THIS_YEAR))
        // February is over, so it is compared with all of January, although that has more days.
        assertEquals(range("2027-01-01", "2027-01-31"), before(Period.LAST_MONTH))
        assertNull(before(Period.ALL_TIME))
        // March has more days than February has.
        assertEquals(range("2027-02-01", "2027-02-28"), Span(Period.THIS_MONTH).before(date("2027-03-30")))
        assertEquals(range("2027-02-01", "2027-02-28"), Span(Period.THIS_MONTH).before(date("2027-03-31")))
        assertEquals(range("2027-02-27", "2027-03-03"), Span(from = date("2027-03-04"), until = date("2027-03-08")).before(today))
        // Half of these days have passed.
        assertEquals(range("2027-02-27", "2027-03-02"), Span(from = date("2027-03-07"), until = date("2027-03-14")).before(today))
        assertNull(Span(from = date("2027-04-01"), until = date("2027-04-02")).before(today))
    }

    @Test
    fun `spending says what a period cost and what stands out`() {
        val book = book(
            expense(1, 1_000, "2027-03-01"), expense(2, 3_000, "2027-03-04", category = 2), expense(3, 2_500, "2027-03-10"),
            // Dated ahead: part of the total, but not of what a day cost so far.
            expense(4, 9_000, "2027-03-20", category = null),
            expense(5, 500, "2027-02-10"), expense(6, 70_000, "2027-02-11"),
            Transaction(7, 800, Direction.INCOME, 1, date("2027-03-02")),
            Transaction(8, 800, Direction.EXPENSE, 1, date("2027-03-02"), Kind.CORRECTION),
            Transaction(9, 800, Direction.EXPENSE, 1, date("2027-03-02"), Kind.UPCOMING, dueDate = today, paid = false),
        )
        val month = book.spending(Span(Period.THIS_MONTH), today)
        assertEquals(listOf(15_500L, 4, 650L, 6_000L), listOf(month.total, month.count.toLong(), month.perDay, month.more))
        assertEquals(4, month.largest?.id)
        assertEquals(null to 9_000L, month.most)
        assertEquals(false, month.isOver)

        val all = book.spending(Span(), today)
        // From the first expense until today.
        assertEquals(77_000L / 29, all.perDay)
        assertNull(all.more)
        val february = book.spending(Span(Period.LAST_MONTH), today)
        assertEquals(true, february.isOver)
        // There was nothing in January, and "70,500 more" would sound like a change.
        assertNull(february.more)
        assertEquals(0, book().spending(Span(), today).total)
    }

    @Test
    fun `the summary is always the same total as everywhere else`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val book = book(*Array(random.nextInt(30)) { expense(it + 1L, random.nextLong(1, 9_999), "${today.minusDays(random.nextLong(-20, 400))}", listOf(null, 1L, 2L).random(random)) })
            val first = today.minusDays(random.nextLong(0, 300))
            (Period.entries.map { Span(it) } + Span(from = first, until = first.plusDays(random.nextLong(0, 60)))).forEach { span ->
                val spending = book.spending(span, today)
                assertEquals(book.ledger.total(Direction.EXPENSE, span.range(today), false), spending.total, "$seed $span")
                val listed = TransactionFilter(direction = Direction.EXPENSE).within(span)
                assertEquals(span, listed.span)
                assertEquals(spending.count, listed.apply(book, today).size)
            }
        }
    }

    @Test
    fun `a tap on the pie finds the slice under it`() {
        val quarters = listOf(1L, 1L, 1L, 1L)
        assertEquals(listOf(0, 0, 1, 2, 3, 3), listOf(0f, 89f, 91f, 200f, 271f, 359.99f).map(quarters::sliceAt))
        assertEquals(1, listOf(99L, 1L).sliceAt(359f))
        // Rounding never leads past the last one.
        assertEquals(2, listOf(1L, 1L, 1L).sliceAt(360f))
    }

    @Test
    fun `the columns go back to the first month`() {
        val filter = TransactionFilter(direction = Direction.EXPENSE)
        assertEquals(6, book(expense(1, 5, "2027-03-01")).monthTotals(filter, today).size)
        val year = book(expense(1, 5, "2026-01-31"), expense(2, 7, "2027-03-01")).monthTotals(filter, today)
        assertEquals(listOf(15, 5L, 7L), listOf(year.size.toLong(), year.first().second, year.last().second))
        assertTrue(book(expense(1, 5, "2001-01-31")).monthTotals(filter, today).size == 60)
    }

    @Test
    fun `a share is rounded, not cut off`() {
        assertEquals(56, percent(3_500_000, 6_294_000)) // 55.6
        assertEquals(33, percent(1, 3))
        assertEquals(67, percent(2, 3))
        assertEquals(100, percent(5, 5))
    }
}
