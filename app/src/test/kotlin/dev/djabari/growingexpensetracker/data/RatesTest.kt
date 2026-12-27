package dev.djabari.growingexpensetracker.data

import calculation.BudgetPost
import calculation.Change
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.ui.budgetPace
import dev.djabari.growingexpensetracker.ui.countedIn
import dev.djabari.growingexpensetracker.ui.currentPeriod
import dev.djabari.growingexpensetracker.ui.runningTotal
import java.math.BigDecimal
import java.math.BigInteger
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RatesTest {
    private val day = LocalDate.parse("2026-12-25")
    private fun table(vararg rates: Pair<String, String>) = rates.associate { it.first to it.second.toBigDecimal() }
    private val public = Rates(table("IDR" to "18422.16829785", "EUR" to "0.9343218", "JPY" to "161.94077995"), day)

    @Test
    fun `amounts are converted through the dollar and rounded once`() {
        assertEquals(1_842_217, public.convert(100, "USD", "IDR"))
        assertEquals(100, public.convert(1_842_217, "IDR", "USD"))
        assertEquals(-1_842_217, public.convert(-100, "USD", "IDR"))
        // 18422.16829785 / 0.9343218
        assertEquals("19717.1556".toBigDecimal(), public.rate("EUR", "IDR")!!.setScale(4, java.math.RoundingMode.HALF_UP))
        assertEquals(12_345, public.convert(12_345, "XYZ", "XYZ"))
    }

    @Test
    fun `an unknown rate is never taken for 1`() {
        assertNull(public.convert(100, "SGD", "IDR"))
        assertNull(Rates().rate("USD", "IDR"))
        assertNull(public.convert(Long.MAX_VALUE, "USD", "IDR"))
    }

    @Test
    fun `the user's own rate wins, both ways, and only for its two currencies`() {
        val own = public.copy(own = listOf(OwnRate("USD", "IDR", BigDecimal(16_000)), OwnRate("SGD", "IDR", BigDecimal(12_000))))
        assertEquals(1_600_000, own.convert(100, "USD", "IDR"))
        assertEquals(100, own.convert(1_600_000, "IDR", "USD"))
        assertEquals(public.convert(1_000_000, "EUR", "IDR"), own.convert(1_000_000, "EUR", "IDR"))
        // Not in the table, but it is known what it is in rupiah.
        assertEquals(75, own.convert(100, "SGD", "USD"))
    }

    @Test
    fun `the public table is read, without what isn't money`() {
        val json = """{"date":"2026-12-25","usd":{"1inch":19.55,"btc":1.1e-5,"idr":18422.16829785,"kwd":0.31185248,"usd":1,"eur":null,"jpy":"x","gbp":-1}}"""
        val table = RateTable.parse(json)!!
        assertEquals(day, table.date)
        assertEquals(table("IDR" to "18422.16829785", "KWD" to "0.31185248", "USD" to "1"), table.perDollar)
        listOf("", "<html>", "[]", "{}", """{"date":"soon","usd":{"idr":1}}""", """{"date":"2026-12-25","usd":{}}""", """{"date":"2026-12-25","usd":5}""").forEach {
            assertNull(RateTable.parse(it), it)
        }
    }

    /** Written out, it would fill the phone's memory, at every start. */
    @Test
    fun `a rate that no currency can have is left out`() {
        fun rates(idr: String) = RateTable.parse("""{"date":"2026-12-25","usd":{"idr":$idr,"kwd":0.3}}""")!!.perDollar.keys
        listOf("1e999999999", "1e-999999999", "1e2147483647", "1e40", "1e-40", "1".repeat(100_000), "0.${"1".repeat(100_000)}").forEach {
            assertEquals(setOf("KWD"), rates(it), it.take(20))
        }
        listOf("1.6e4", "1.1e-5", "16000.00000000001", "0.00000000001").forEach { assertEquals(setOf("IDR", "KWD"), rates(it), it) }
    }

    /** Whatever is in a book, a total is off by at most the rounding of one amount in each currency. */
    @Test
    fun `totals in every currency are what exact arithmetic gives`() {
        val exact = mapOf("USD" to BigDecimal.ONE) + public.perDollar
        repeat(400) { seed ->
            val random = Random(seed)
            val currencies = exact.keys.toList()
            val sources = List(random.nextInt(1, 6)) { Source(it + 1L, random.nextLong(-50_000_000, 50_000_000), currencies.random(random)) }
            val currencyOf = sources.associate { it.id to it.currency }
            val post = BudgetPost(1, 1_000_000, day.withDayOfMonth(1), currency = currencies.random(random))
            val transactions = List(random.nextInt(0, 40)) {
                val to = sources.random(random).id
                val from = sources.random(random).id
                val direction = if (to == from) listOf(Direction.INCOME, Direction.EXPENSE).random(random) else Direction.entries.random(random)
                Transaction(
                    it + 1L, random.nextLong(1, 10_000_000), direction, from, day.minusDays(random.nextLong(0, 40)), categoryId = null,
                    toSourceId = to.takeIf { direction == Direction.TRANSFER },
                    arrived = if (direction == Direction.TRANSFER && currencyOf[from] != currencyOf[to]) random.nextLong(1, 10_000_000) else null,
                )
            }
            val ledger = (Ledger.load(sources, emptyList(), listOf(post), transactions) as Change.Accepted).ledger
            val main = currencies.random(random)
            val book = Book(ledger, settings = Settings(main, 2), rates = public)
            fun worth(amount: Long, currency: String, into: String): Double = amount.toDouble() * exact.getValue(into).toDouble() / exact.getValue(currency).toDouble()
            fun assertClose(expected: Double, actual: Long, what: String) = assertTrue(abs(expected - actual) <= currencies.size * 0.5 + 0.01, "seed $seed: $what is $actual, not $expected")

            assertClose(sources.sumOf { worth(ledger.balance(it.id), it.currency, main) }, book.sum { it.netWorth() }, "net worth")
            for (direction in listOf(Direction.INCOME, Direction.EXPENSE)) {
                val all = transactions.filter { it.direction == direction }
                assertClose(all.sumOf { worth(it.amount, currencyOf.getValue(it.sourceId), main) }, book.sum { it.total(direction) }, "$direction")
                assertEquals(book.sum { it.total(direction) }, book.sumOf(all), "seed $seed")
                assertEquals(book.sum { it.total(direction) }, book.sums { it.totalByCategory(direction) }.values.sum(), "seed $seed")
            }
            // The card, the end of its line and the list below it say the same.
            val period = post.currentPeriod(day)
            val spent = book.budgetPace(post, period, day).spent
            val counted = book.countedIn(post, period)
            assertClose(counted.sumOf { worth(it.amount, currencyOf.getValue(it.sourceId), post.currency) }, spent, "budget")
            assertEquals(spent, book.runningTotal(counted, period, period.endExclusive, post.currency).last(), "seed $seed")
            val filter = TransactionFilter(budgetPostId = 1, from = period.start, until = period.endExclusive.minusDays(1), onlyCounted = true)
            assertEquals(post.currency, filter.currency(book))
            assertEquals(spent, book.sumOf(filter.apply(book, day), post.currency), "seed $seed")
        }
    }

    @Test
    fun `what has no rate is left out and named`() {
        val ledger = (Ledger.load(listOf(Source(1, 100, "USD"), Source(2, 500, "SGD")), emptyList(), emptyList(), emptyList()) as Change.Accepted).ledger
        val book = Book(ledger, settings = Settings("USD", 2), rates = public)
        assertEquals(100, book.sum { it.netWorth() })
        assertEquals(listOf("SGD"), book.withoutRate)
        assertEquals(emptyList(), book.copy(rates = public.copy(own = listOf(OwnRate("USD", "SGD", "1.25".toBigDecimal())))).withoutRate)
        assertEquals(BigInteger.valueOf(500), book.copy(rates = public.copy(own = listOf(OwnRate("USD", "SGD", "1.25".toBigDecimal())))).sum { it.netWorth() }.toBigInteger())
    }
}
