package djabari.dev.growingexpensetracker.ui

import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import djabari.dev.growingexpensetracker.spec.Period
import djabari.dev.growingexpensetracker.spec.TransactionFilter
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class FiltersTest {
    private fun date(text: String) = LocalDate.parse(text)

    @Test
    fun `periods across a year boundary`() {
        val today = date("2027-01-03")
        fun range(start: String, end: String) = DateRange(date(start), date(end))
        assertEquals(range("2026-12-28", "2027-01-04"), Period.LAST_7_DAYS.range(today))
        assertEquals(range("2027-01-01", "2027-02-01"), Period.THIS_MONTH.range(today))
        assertEquals(range("2026-12-01", "2027-01-01"), Period.LAST_MONTH.range(today))
        assertEquals(range("2026-08-01", "2027-02-01"), Period.LAST_6_MONTHS.range(today))
        assertEquals(range("2027-01-01", "2028-01-01"), Period.THIS_YEAR.range(today))
        assertEquals(null, Period.ALL_TIME.range(today))
    }

    @Test
    fun `newest first, then limited, and transfers match both sources`() {
        val today = date("2027-01-03")
        val ledger = (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0)), emptyList(), emptyList(),
                listOf(
                    Transaction(1, 5, Direction.EXPENSE, 1, date("2027-01-02")),
                    Transaction(2, 5, Direction.EXPENSE, 1, date("2026-11-01")),
                    Transaction(3, 5, Direction.TRANSFER, 1, date("2027-01-02"), toSourceId = 2),
                    Transaction(4, 5, Direction.INCOME, 2, date("2027-01-03")),
                ),
            ) as Change.Accepted
            ).ledger
        fun ids(filter: TransactionFilter) = filter.apply(ledger, today).map { it.id }
        assertEquals(listOf<Long>(4, 3, 1, 2), ids(TransactionFilter()))
        assertEquals(listOf<Long>(4, 3), ids(TransactionFilter(limit = 2)))
        assertEquals(listOf<Long>(4, 3), ids(TransactionFilter(sourceId = 2)))
        assertEquals(listOf<Long>(1), ids(TransactionFilter(Period.THIS_MONTH, Direction.EXPENSE)))
    }

    @Test
    fun `net worth points cover the period up to today`() {
        val today = date("2027-01-03")
        val ledger = (
            Ledger.load(
                listOf(Source(1, 100)), emptyList(), emptyList(),
                listOf(Transaction(1, 30, Direction.EXPENSE, 1, date("2026-10-10"))),
            ) as Change.Accepted
            ).ledger
        val points = netWorthPoints(ledger, Period.LAST_6_MONTHS, today)
        assertEquals(60, points.size)
        assertEquals(NetWorthPoint(date("2026-08-01"), 100), points.first())
        assertEquals(NetWorthPoint(today, 70), points.last())
        assertEquals(3, netWorthPoints(ledger, Period.THIS_MONTH, today).size)
        assertEquals(date("2026-12-31"), netWorthPoints(ledger, Period.LAST_MONTH, today).last().date)
        assertEquals(listOf(NetWorthPoint(today, 0)), netWorthPoints(Ledger.EMPTY, Period.ALL_TIME, today))
    }
}
