package dev.djabari.growingexpensetracker.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetPost
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Refusal
import calculation.Transaction
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.BackupResult
import dev.djabari.growingexpensetracker.transfer.Csv
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrencyStoreTest {
    private val database = Room.inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver()).build()
    private val store = LedgerStore(database)
    private val book get() = store.book.value!!
    private val day = LocalDate.parse("2026-12-25")

    @AfterTest
    fun close() = database.close()

    private fun SaveResult.id() = (this as SaveResult.Saved).id
    private suspend fun reloaded() = LedgerStore(database).run { load(); this.book.value!! }
    /** A Ledger is only the same as itself, so its parts are compared. */
    private fun assertSame(one: Book, other: Book) {
        fun parts(book: Book) = book.ledger.run { listOf(sources, categories, budgets, transactions) } + book.copy(ledger = Ledger.EMPTY)
        assertEquals(parts(one), parts(other))
    }
    private fun refused(result: SaveResult) = (result as SaveResult.Refused).reason

    private suspend fun fill(): List<Long> {
        store.load()
        store.chooseCurrency("IDR", 0)
        val bank = store.addSource("Bank", 1_000_000_00).id()
        val dollars = store.addSource("Dollars", 100_00, "USD").id()
        store.addBudgetPost("Travel", BudgetPost(0, 50_00, day.withDayOfMonth(1), currency = "USD"))
        store.addBudgetPost("Home", BudgetPost(0, 500_000_00, day.withDayOfMonth(1)))
        store.addTransaction(Transaction(0, 160_000_00, Direction.TRANSFER, bank, day, toSourceId = dollars, arrived = 10_00))
        store.saveRates(mapOf("IDR" to BigDecimal("16000"), "JPY" to BigDecimal("150.5")), day)
        store.setOwnRate("USD", "IDR", BigDecimal("15500.25"))
        return listOf(bank, dollars)
    }

    @Test
    fun `each account and budget has its own currency, and switching the main one changes no record`() = runBlocking {
        val (bank, dollars) = fill()
        assertEquals(840_000_00, book.ledger.balance(bank))
        assertEquals(110_00, book.ledger.balance(dollars))
        assertEquals(listOf("USD", "IDR"), book.ledger.budgets.map { it.currency })
        assertEquals(840_000_00L + 1_705_027_50, book.sum { it.netWorth() })
        assertSame(book, reloaded())

        val before = book.ledger
        assertTrue(store.showIn("USD"))
        assertEquals("USD", book.main)
        assertEquals(before.transactions, book.ledger.transactions)
        assertEquals(before.sources to before.budgets, book.ledger.sources to book.ledger.budgets)
        assertEquals(164_19, book.sum { it.netWorth() })
        assertTrue(store.showIn("IDR"))
        assertEquals(840_000_00L + 1_705_027_50, book.sum { it.netWorth() })
        assertSame(book, reloaded())
    }

    @Test
    fun `what belongs together stays in one currency`() = runBlocking {
        val (bank, dollars) = fill()
        assertEquals(Refusal.CURRENCY_MISMATCH, refused(store.mergeSource(bank, dollars)))
        assertEquals(Refusal.CURRENCY_MISMATCH, refused(store.updateSource(dollars, "Dollars", 100_00, "IDR")))
        // What arrived is needed exactly when money is exchanged.
        assertEquals(Refusal.CURRENCY_MISMATCH, refused(store.addTransaction(Transaction(0, 1, Direction.TRANSFER, bank, day, toSourceId = dollars))))
        val loan = store.addTransaction(Transaction(0, 50_00, Direction.EXPENSE, dollars, day, Kind.LENT)).id()
        assertEquals(Refusal.CURRENCY_MISMATCH, refused(store.addTransaction(Transaction(0, 50_00, Direction.INCOME, bank, day, Kind.REPAYMENT, loanId = loan))))
        // One that was chosen by mistake can be corrected. No amount changes.
        val yen = store.addSource("Yen", 700).id()
        store.addTransaction(Transaction(0, 300, Direction.INCOME, yen, day))
        store.updateSource(yen, "Yen", 700, "JPY").id()
        assertEquals(1_000, book.ledger.balance(yen))
        assertEquals("JPY", reloaded().currencyOf(yen))
    }

    @Test
    fun `more decimals keep what arrived`() = runBlocking {
        fill()
        assertTrue(store.setDecimals(3))
        assertEquals(10_000, book.ledger.transactions.single().arrived)
        assertTrue(store.setDecimals(2))
        assertEquals(1_000, book.ledger.transactions.single().arrived)
        // Half a dollar arrived, which whole dollars can't say.
        store.updateTransaction(book.ledger.transactions.single().copy(arrived = 50), Details())
        assertFalse(store.setDecimals(0))
        assertEquals(50, book.ledger.transactions.single().arrived)
    }

    @Test
    fun `a file has every currency and the rates it needs`() = runBlocking {
        fill()
        val csv = Backup.export(book, null)
        val read = assertIs<BackupResult.Ready>(Backup.read(Csv.read(csv)!!)).import.book
        assertEquals(book.ledger.sources, read.ledger.sources)
        assertEquals(book.ledger.budgets, read.ledger.budgets)
        assertEquals(book.ledger.transactions, read.ledger.transactions)
        // Yen aren't used, so their rate isn't in the file.
        assertEquals(book.rates.copy(perDollar = mapOf("IDR" to BigDecimal("16000"))), read.rates)
        assertEquals(book.sum { it.netWorth() }, read.sum { it.netWorth() })
        val tables = Backup.tables(book, null).mapValues { (_, rows) -> rows.drop(1).map { rows.first().zip(it).toMap() } }
        assertSame(read, assertIs<BackupResult.Ready>(Backup.read(Backup.fromTables(tables)!!)).import.book)
        // An app that knows only one currency must refuse it instead of adding rupiah to dollars.
        assertTrue(csv.lines()[1].startsWith("settings,2,IDR"))

        val newer = LocalDate.parse("2027-01-01")
        store.saveRates(mapOf("IDR" to BigDecimal("17000")), newer)
        store.replaceEverything(read) {}
        assertEquals(newer, book.rates.date)
        assertEquals(1, book.rates.own.size)
        assertSame(book, reloaded())
    }

    @Test
    fun `a file with a single currency can still be read by the first version`() = runBlocking {
        store.load()
        store.chooseCurrency("IDR", 0)
        store.addSource("Bank", 100)
        assertTrue(Backup.export(book, null).lines()[1].startsWith("settings,1,IDR"))
        // And one of that version has no column for currencies.
        val old = "record,id,name,date,amount,decimals,count_loans\nsettings,1,IDR,,,2,false\nsource,1,Bank,,5.00,,\n"
        assertEquals("IDR", assertIs<BackupResult.Ready>(Backup.read(Csv.read(old)!!)).import.book.ledger.sources.single().currency)
    }

    @Test
    fun `rates are only downloaded when they are needed, and not all the time`() = runBlocking {
        var time = Instant.parse("2026-12-26T01:00:00Z")
        val clock = object : Clock() {
            override fun instant() = time
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
        }
        var asked = 0
        var answer: RateTable? = RateTable(day, mapOf("IDR" to BigDecimal("16000")))
        val keeper = RateKeeper(store, { asked++; answer }, clock)
        store.load()
        store.chooseCurrency("IDR", 0)
        assertFalse(keeper.refresh())
        assertEquals(0, asked)

        store.addSource("Dollars", 100, "USD")
        assertTrue(keeper.refresh())
        assertEquals(1, asked)
        assertEquals(emptyList(), book.withoutRate)
        // The table of today isn't out yet. Asking again every time the app opens would not help.
        assertTrue(keeper.refresh())
        assertEquals(1, asked)
        time += Duration.ofMinutes(61)
        answer = RateTable(day.plusDays(1), mapOf("IDR" to BigDecimal("16100")))
        assertTrue(keeper.refresh())
        assertEquals(2, asked)
        time += Duration.ofHours(5)
        assertTrue(keeper.refresh(now = true))
        assertEquals(2, asked)

        // Without a connection the old ones stay, and it says so.
        time += Duration.ofDays(5)
        answer = null
        assertFalse(keeper.refresh())
        assertFalse(keeper.refresh(now = true))
        assertEquals(4, asked)
        assertEquals(BigDecimal("16100"), book.rates.rate("USD", "IDR")!!.stripTrailingZeros().setScale(0))
    }
}
