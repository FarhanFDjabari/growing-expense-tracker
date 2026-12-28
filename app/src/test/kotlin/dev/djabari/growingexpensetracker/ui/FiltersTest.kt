package dev.djabari.growingexpensetracker.ui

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
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.sumOrNull
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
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
        fun ids(filter: TransactionFilter) = filter.apply(Book(ledger), today).map { it.id }
        assertEquals(listOf<Long>(4, 3, 1, 2), ids(TransactionFilter()))
        assertEquals(listOf<Long>(4, 3), ids(TransactionFilter(limit = 2)))
        assertEquals(listOf<Long>(4, 3), ids(TransactionFilter(sourceId = 2)))
        assertEquals(listOf<Long>(1), ids(TransactionFilter(Period.THIS_MONTH, Direction.EXPENSE)))
    }

    @Test
    fun `a skipped bill is in the history, adds nothing to its day and isn't upcoming`() {
        val today = date("2027-01-03")
        fun bill(id: Long, due: String) = Transaction(id, 50, Direction.EXPENSE, 1, date(due), Kind.SUBSCRIPTION, dueDate = date(due), paid = false)
        val ledger = (
            Ledger.load(
                listOf(Source(1, 0, "USD")), emptyList(), listOf(BudgetPost(1, 100, date("2027-01-01"), currency = "USD")),
                listOf(Transaction(1, 5, Direction.EXPENSE, 1, date("2027-01-02")), bill(2, "2027-01-02"), bill(3, "2027-02-02"), bill(4, "2027-01-01")),
            ) as Change.Accepted
            ).ledger
        val book = Book(ledger, details = listOf(2L, 4L).associateWith { Details(skipped = true) }, settings = Settings("USD", 2))
        val listing = TransactionFilter().listing(book, today)
        assertEquals(listOf(3L), listing.upcoming.map { it.id })
        assertEquals(listOf(listOf(2L, 1L), listOf(4L)), listing.days.map { day -> day.transactions.map { it.id } })
        assertEquals(listOf(-5L, null), listing.days.map { it.total })
        assertEquals(listOf(3L), TransactionFilter(unpaid = true).apply(book, today).map { it.id })
        // What a total is made of has only what counts.
        assertEquals(listOf(1L), TransactionFilter(onlyCounted = true).apply(book, today).map { it.id })
        assertEquals(5, ledger.budgetSpent(1, DateRange(date("2027-01-01"), date("2027-02-01"))))
    }

    @Test
    fun `within a day the latest is first, and what has no time comes last`() {
        val ids = 1L..5L
        val ledger = (
            Ledger.load(
                listOf(Source(1, 0)), emptyList(), emptyList(),
                ids.map { Transaction(it, 5, Direction.EXPENSE, 1, date(if (it == 5L) "2026-12-01" else "2026-12-02")) },
            ) as Change.Accepted
            ).ledger
        val times = mapOf(1L to LocalTime.of(20, 0), 2L to null, 3L to LocalTime.of(8, 0), 4L to null, 5L to LocalTime.of(23, 0))
        val book = Book(ledger, mapOf(1L to "Bank"), details = times.mapValues { Details(time = it.value) })
        assertEquals(listOf(1L, 3L, 4L, 2L, 5L), TransactionFilter().apply(book, date("2026-12-31")).map { it.id })
    }

    @Test
    fun `a day adds up what its rows show`() {
        val today = date("2027-01-03")
        val ledger = (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0)), emptyList(), emptyList(),
                listOf(
                    Transaction(1, 1_050, Direction.EXPENSE, 1, date("2027-01-02")),
                    Transaction(2, 725, Direction.EXPENSE, 1, date("2027-01-02")),
                    Transaction(3, 5_000, Direction.INCOME, 1, date("2027-01-02")),
                    // Neither of these moves money in or out yet.
                    Transaction(4, 300, Direction.TRANSFER, 1, date("2027-01-02"), toSourceId = 2),
                    Transaction(5, 900, Direction.EXPENSE, 1, date("2027-01-02"), Kind.UPCOMING, dueDate = date("2027-02-01"), paid = false),
                    Transaction(6, 300, Direction.TRANSFER, 1, date("2027-01-01"), toSourceId = 2),
                    Transaction(7, 200, Direction.EXPENSE, 1, date("2026-12-31"), Kind.LENT),
                ),
            ) as Change.Accepted
            ).ledger
        fun totals(filter: TransactionFilter) = filter.days(Book(ledger), today).map { it.date.dayOfMonth to it.total }
        assertEquals(listOf(2 to 3_225L, 1 to null, 31 to -200L), totals(TransactionFilter()))
        assertEquals(listOf(2 to -1_775L, 31 to -200L), totals(TransactionFilter(direction = Direction.EXPENSE)))
        // A list that ends in the middle of a day can't say what the day added up to.
        assertEquals(listOf(2 to null), totals(TransactionFilter(limit = 3)))
        // The bill isn't one of them.
        assertEquals(listOf(2 to 3_225L), totals(TransactionFilter(limit = 4)))
    }

    @Test
    fun `unpaid bills come in the order they are due`() {
        val today = date("2027-01-03")
        fun bill(id: Long, due: String, paid: Boolean = false) =
            Transaction(id, 100, Direction.EXPENSE, 1, date("2027-01-01"), Kind.UPCOMING, dueDate = date(due), paid = paid)
        val ledger = (
            Ledger.load(
                listOf(Source(1, 0)), emptyList(), emptyList(),
                listOf(bill(1, "2027-02-01"), bill(2, "2027-01-02"), bill(3, "2027-01-10", paid = true), bill(4, "2027-02-01"), Transaction(5, 7, Direction.INCOME, 1, today)),
            ) as Change.Accepted
            ).ledger
        val days = TransactionFilter(unpaid = true).days(Book(ledger), today)
        assertEquals(listOf("2027-01-02" to listOf(2L), "2027-02-01" to listOf(1L, 4L)), days.map { "${it.date}" to it.transactions.map { t -> t.id } })
        assertEquals(listOf(null, null), days.map { it.total })
        // In any other list, they are apart from what has happened, whatever its limit.
        val listing = TransactionFilter(limit = 1).listing(Book(ledger), today)
        assertEquals(listOf(2L, 1L, 4L), listing.upcoming.map { it.id })
        assertEquals(listOf(listOf(5L)), listing.days.map { day -> day.transactions.map { it.id } })
        assertEquals(setOf(5L, 3L), TransactionFilter().listing(Book(ledger), today).days.flatMap { it.transactions }.map { it.id }.toSet())
        assertEquals(emptyList(), TransactionFilter(direction = Direction.INCOME).listing(Book(ledger), today).upcoming)
        // This month is about when they are due, not when they were written down.
        val month = TransactionFilter(unpaid = true, period = Period.THIS_MONTH).apply(Book(ledger), today)
        assertEquals(listOf(2L), month.map { it.id })
    }

    @Test
    fun `a search finds notes, names and amounts, and every word has to fit`() {
        val today = date("2027-01-03")
        val ledger = (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0)), listOf(1), emptyList(),
                listOf(
                    Transaction(1, 4_500_050, Direction.EXPENSE, 1, date("2027-01-01"), categoryId = 1),
                    Transaction(2, 1_200, Direction.TRANSFER, 1, date("2027-01-02"), toSourceId = 2),
                    Transaction(3, 45_000, Direction.EXPENSE, 2, date("2027-01-03"), Kind.LENT),
                ),
            ) as Change.Accepted
            ).ledger
        val book = Book(
            ledger, mapOf(1L to "Bank", 2L to "E-wallet"), mapOf(1L to "Eating out"), details = mapOf(1L to Details("Lunch with Rani"), 3L to Details(person = "Rani")),
            settings = Settings("IDR", 2),
        )
        fun found(text: String) = TransactionFilter(search = text).apply(book, today).map { it.id }
        assertEquals(listOf(3L, 2L, 1L), found("  "))
        assertEquals(listOf(3L, 1L), found("rani"))
        assertEquals(listOf(1L), found("rani  LUNCH"))
        assertEquals(listOf(3L, 2L), found("wallet"))
        // 45,000.50 and 450.00
        assertEquals(listOf(3L, 1L), found("45"))
        listOf("45000", "45.000", "45,000", "45.000,50").forEach { assertEquals(listOf(1L), found(it), it) }
        assertEquals(emptyList(), found("46"))
        assertEquals(listOf(1L), TransactionFilter(search = "rani", sourceId = 1).apply(book, today).map { it.id })
    }

    /** Whatever total is tapped, the list that opens adds up to exactly that. */
    @Test
    fun `a list of what counts adds up to the total it explains`() {
        val today = date("2027-01-20")
        val kinds = listOf(Kind.DEFAULT, Kind.LENT, Kind.BORROWED, Kind.CORRECTION, Kind.UPCOMING)
        val transactions = (1L..200L).map { id ->
            val kind = kinds[(id % kinds.size).toInt()]
            val direction = when {
                kind == Kind.LENT -> Direction.EXPENSE
                kind == Kind.BORROWED -> Direction.INCOME
                kind == Kind.DEFAULT -> Direction.entries[(id / 5 % 3).toInt()]
                else -> if (id % 2 == 0L) Direction.INCOME else Direction.EXPENSE
            }
            Transaction(
                id, id * 7, direction, 1, date("2026-11-20").plusDays(id % 70), kind,
                categoryId = if (kind == Kind.CORRECTION || direction == Direction.TRANSFER || id % 4 == 0L) null else id % 3 + 1,
                toSourceId = if (direction == Direction.TRANSFER) 2 else null,
                dueDate = if (kind == Kind.UPCOMING) today else null, paid = kind != Kind.UPCOMING || id % 3 == 0L,
            )
        }
        val ledger = (Ledger.load(listOf(Source(1, 0), Source(2, 0)), listOf(1, 2, 3), emptyList(), transactions) as Change.Accepted).ledger
        fun sum(filter: TransactionFilter) = abs(Book(ledger).run { sumOrNull(filter.apply(this, today)) } ?: 0)
        for (loans in listOf(false, true)) for (period in Period.entries) for (direction in listOf(Direction.INCOME, Direction.EXPENSE)) {
            val counted = TransactionFilter(period, direction, onlyCounted = true, countLoans = loans)
            assertEquals(ledger.total(direction, period.range(today), loans), sum(counted), "$loans $period $direction")
            val byCategory = ledger.totalByCategory(direction, period.range(today), loans)
            byCategory.forEach { (category, total) ->
                assertEquals(total, sum(counted.copy(categoryId = category ?: TransactionFilter.UNCATEGORIZED)), "$loans $period $direction $category")
            }
        }
        // Dates of its own, both included.
        val days = TransactionFilter(from = date("2026-12-01"), until = date("2026-12-31")).apply(Book(ledger), today).map { it.date }
        assertEquals(date("2026-12-31") to date("2026-12-01"), days.first() to days.last())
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
        val book = Book(ledger)
        val points = netWorthPoints(book, Period.LAST_6_MONTHS.range(today), today)
        assertEquals(60, points.size)
        assertEquals(NetWorthPoint(date("2026-08-01"), 100), points.first())
        assertEquals(NetWorthPoint(today, 70), points.last())
        assertEquals(3, netWorthPoints(book, Period.THIS_MONTH.range(today), today).size)
        assertEquals(date("2026-12-31"), netWorthPoints(book, Period.LAST_MONTH.range(today), today).last().date)
        assertEquals(listOf(NetWorthPoint(today, 0)), netWorthPoints(Book(), Period.ALL_TIME.range(today), today))
    }
}
