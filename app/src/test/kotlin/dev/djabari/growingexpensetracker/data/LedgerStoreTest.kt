package dev.djabari.growingexpensetracker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import calculation.Refusal
import calculation.Transaction
import dev.djabari.growingexpensetracker.ui.form.saveDraft
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LedgerStoreTest {
    private val database = Room
        .inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val store = LedgerStore(database)
    private val book get() = store.book.value!!
    private val day = LocalDate.parse("2027-01-31")

    @AfterTest
    fun close() = database.close()

    private fun SaveResult.id() = (this as SaveResult.Saved).id

    /** What a restarted app would read. */
    private suspend fun reloaded() = LedgerStore(database).run { load(); this.book.value!! }

    private fun expense(source: Long, amount: Long = 100, category: Long? = null, post: Long? = null) =
        Transaction(0, amount, Direction.EXPENSE, source, day, categoryId = category, budgetPostId = post)

    @Test
    fun `everything is the same after a restart`() = runBlocking {
        val bank = store.addSource("Bank", 10_000).id()
        val cash = store.addSource("Cash").id()
        val food = store.addCategory("Food").id()
        val fun_ = store.addCategory("Fun").id()
        val post = store.addBudgetPost(
            "Life",
            BudgetPost(0, 5_000, day, day.plusYears(1), BudgetCycle.YEARLY, CategoryRule.Except(setOf(fun_))),
        ).id()
        store.addBudgetPost("Fun only", BudgetPost(0, 1, day, rule = CategoryRule.Only(setOf(fun_))))
        store.addBudgetPost("All", BudgetPost(0, 1, day))
        val picked = store.addBudgetPost("Trip", BudgetPost(0, 1, day, day.plusDays(9), BudgetCycle.ONCE, CategoryRule.Chosen)).id()
        store.addTransaction(expense(bank, 1_200, food, picked), Details(notes = "Lunch"))
        store.addTransaction(Transaction(0, 500, Direction.TRANSFER, bank, day, toSourceId = cash))
        val loan = store.addTransaction(
            Transaction(0, 300, Direction.EXPENSE, cash, day, Kind.LENT), Details(person = "Sam"),
        ).id()
        store.addTransaction(Transaction(0, 100, Direction.INCOME, cash, day, Kind.REPAYMENT, loanId = loan))
        store.addTransaction(
            Transaction(0, 70, Direction.EXPENSE, bank, day, Kind.UPCOMING, dueDate = day.plusDays(3), paid = false),
        )
        store.addTransaction(
            Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING),
            Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        )

        val after = reloaded()
        assertSame(book, after)
        assertEquals(9_200, after.ledger.balance(bank))
        val year = after.ledger.budgets.single { it.id == post }.periodOn(day)!!
        assertEquals(listOf(1_200L, 1_200L), listOf(post, picked).map { after.ledger.budgetSpent(it, year) })
        assertEquals(300, after.ledger.balance(cash))
        assertEquals(200, after.ledger.outstanding(loan))
    }

    @Test
    fun `a refused change saves nothing`() = runBlocking {
        val bank = store.addSource("Bank").id()
        store.addTransaction(expense(bank))
        val before = book

        assertEquals(SaveResult.Refused(Refusal.UNKNOWN_SOURCE), store.addTransaction(expense(source = 99)))
        assertEquals(SaveResult.Refused(Refusal.INVALID_FIELDS), store.addTransaction(expense(bank, amount = 0)))
        assertEquals(SaveResult.Refused(Refusal.SOURCE_IN_USE), store.deleteSource(bank))
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.renameCategory(99, "Ghost"))
        assertEquals(
            SaveResult.Refused(Refusal.UNKNOWN_CATEGORY),
            store.addBudgetPost("Life", BudgetPost(0, 100, day, rule = CategoryRule.Only(setOf(99)))),
        )
        assertEquals(before, book)
        assertSame(before, reloaded())
        assertTrue(database.ledgerDao().budgetPostCategories().isEmpty())
    }

    @Test
    fun `deleting a category in use can move its transactions to Uncategorized`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val food = store.addCategory("Food").id()
        val post = store.addBudgetPost("Trip", BudgetPost(0, 1_000, day, rule = CategoryRule.Chosen)).id()
        val lunch = store.addTransaction(expense(bank, 100, food, post), Details(notes = "Lunch")).id()

        assertEquals(SaveResult.Refused(Refusal.CATEGORY_IN_USE), store.deleteCategory(food))
        assertEquals(SaveResult.Saved(food), store.deleteCategory(food, moveTransactions = true))

        val moved = book.ledger.transactions.single()
        assertNull(moved.categoryId)
        assertEquals(post, moved.budgetPostId)
        assertEquals("Lunch", book.details.getValue(lunch).notes)
        assertSame(book, reloaded())
    }

    @Test
    fun `a category named in a budget rule is refused and moves nothing`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val food = store.addCategory("Food").id()
        store.addBudgetPost("Life", BudgetPost(0, 1_000, day, rule = CategoryRule.Only(setOf(food))))
        store.addTransaction(expense(bank, 100, food))

        assertEquals(
            SaveResult.Refused(Refusal.CATEGORY_IN_USE),
            store.deleteCategory(food, moveTransactions = true),
        )
        assertEquals(food, book.ledger.transactions.single().categoryId)
        assertSame(book, reloaded())
    }

    @Test
    fun `deleting a budget post in use can make its expenses unassigned`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val food = store.addCategory("Food").id()
        val post = store.addBudgetPost("Trip", BudgetPost(0, 1_000, day, rule = CategoryRule.Chosen)).id()
        store.addTransaction(expense(bank, 100, food, post))

        assertEquals(SaveResult.Refused(Refusal.BUDGET_IN_USE), store.deleteBudgetPost(post))
        assertEquals(SaveResult.Saved(post), store.deleteBudgetPost(post, moveTransactions = true))
        assertNull(book.ledger.transactions.single().budgetPostId)
        assertSame(book, reloaded())
        assertTrue(database.ledgerDao().budgetPostCategories().isEmpty())
    }

    @Test
    fun `missed repeats are added once and keep the original day`() = runBlocking {
        val bank = store.addSource("Bank").id()
        store.addTransaction(
            Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING),
            Details(notes = "Salary", repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        )

        store.addDueRepeats(LocalDate.parse("2027-02-27"))
        assertEquals(1, book.ledger.transactions.size)

        repeat(2) { store.addDueRepeats(LocalDate.parse("2027-04-30")) }
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"),
            book.ledger.transactions.map { it.date.toString() },
        )
        assertEquals(3_600, book.ledger.balance(bank))
        assertTrue(book.details.values.all { it.notes == "Salary" })
        assertEquals(1, book.details.values.count { it.repeat != null })
        assertSame(book, reloaded())
    }

    @Test
    fun `a new amount carries forward, and deleting the newest ends the series`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val first = store.addTransaction(
            Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING),
            Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        store.updateTransaction(
            book.ledger.transactions.single().copy(amount = 1_000), book.details.getValue(first),
        )
        store.addDueRepeats(LocalDate.parse("2027-02-28"))
        assertEquals(listOf(1_000L, 1_000L), book.ledger.transactions.map { it.amount })

        store.deleteTransaction(book.ledger.transactions.last().id)
        store.addDueRepeats(LocalDate.parse("2028-01-01"))
        assertEquals(1, book.ledger.transactions.size)
    }

    @Test
    fun `deleting the newest can keep the series going without adding it again`() = runBlocking {
        val bank = store.addSource("Bank").id()
        store.addTransaction(
            Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING),
            Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        )
        store.addDueRepeats(LocalDate.parse("2027-03-31"))
        val (january, february, march) = book.ledger.transactions.map { it.id }
        assertEquals(february, book.successorOf(march))
        assertNull(book.successorOf(february))

        store.deleteTransaction(march, keepRepeating = true)
        store.addDueRepeats(LocalDate.parse("2027-04-29"))
        assertEquals(listOf(january, february), book.ledger.transactions.map { it.id })
        store.addDueRepeats(LocalDate.parse("2027-04-30"))
        assertEquals("2027-04-30", book.ledger.transactions.last().date.toString())
        assertSame(book, reloaded())
    }

    @Test
    fun `the currency can be chosen only once`() = runBlocking {
        store.load()
        assertNull(book.settings)
        assertEquals(false, store.setCountLoansInTotals(true))
        assertTrue(store.chooseCurrency("JPY", 0))
        assertEquals(false, store.chooseCurrency("USD", 2))
        assertTrue(store.setCountLoansInTotals(true))
        assertEquals(Settings("JPY", 2, countLoansInTotals = true), book.settings)
        assertSame(book, reloaded())
    }

    /** What the app makes of a database of an older [version] that holds what [fill] puts in it. */
    private suspend fun updatedFrom(version: Int, fill: (SQLiteDatabase) -> Unit): Book {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("old.db")
        val file = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/${AppDatabase::class.qualifiedName}/$version.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            fill(old)
            old.version = version
        }
        val updated = Room.databaseBuilder<AppDatabase>(context, "old.db").setDriver(AndroidSQLiteDriver()).build()
        return LedgerStore(updated).run { load(); this.book.value!! }.also { updated.close() }
    }

    @Test
    fun `a conversation from version 7 is kept`() = runBlocking {
        updatedFrom(7) { it.execSQL("INSERT INTO chat_messages (id, fromUser, text) VALUES (1, 1, 'Hello')") }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updated = Room.databaseBuilder<AppDatabase>(context, "old.db").setDriver(AndroidSQLiteDriver()).build()
        assertEquals(listOf("Hello" to false), updated.chatDao().messages().map { it.text to it.overview })
        updated.close()
    }

    /** Until version 9, the chat filled in transactions itself. What it said stays, without them. */
    @Test
    fun `a conversation with filled-in transactions is kept`() = runBlocking {
        updatedFrom(9) { it.execSQL("INSERT INTO chat_messages (id, fromUser, text, entries) VALUES (1, 1, 'Lunch 5', NULL), (2, 0, 'Please check it', '[{\"transaction\":{}}]')") }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updated = Room.databaseBuilder<AppDatabase>(context, "old.db").setDriver(AndroidSQLiteDriver()).build()
        assertEquals(listOf("Lunch 5" to null, "Please check it" to null), updated.chatDao().messages().map { it.text to it.line })
        updated.close()
    }

    private fun SQLiteDatabase.addLunch() {
        execSQL("INSERT INTO sources (id, name, openingBalance) VALUES (3, 'Bank', 500)")
        execSQL(
            "INSERT INTO transactions (id, amount, direction, kind, sourceId, date, paid, notes) " +
                "VALUES (7, 120, 'EXPENSE', 'DEFAULT', 3, '2026-12-24', 1, 'Lunch')",
        )
    }

    @Test
    fun `a budget that starts to count by category lets go of what was picked`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val food = store.addCategory("Food").id()
        val trip = BudgetPost(0, 1_000, day, rule = CategoryRule.Chosen)
        val post = store.addBudgetPost("Trip", trip).id()
        store.addTransaction(expense(bank, 100, null, post))
        store.addTransaction(expense(bank, 30, food))
        assertEquals(SaveResult.Saved(post), store.updateBudgetPost("Trip", trip.copy(id = post, rule = CategoryRule.Only(setOf(food)))))
        assertTrue(book.ledger.transactions.all { it.budgetPostId == null })
        assertEquals(30, book.ledger.budgetSpent(post, trip.periodOn(day)!!))
        assertSame(book, reloaded())
    }

    @Test
    fun `what a budget leaves out follows when something is deleted or merged`() = runBlocking {
        val (bank, cash, card) = listOf("Bank", "Cash", "Card").map { store.addSource(it).id() }
        val some = store.addBudgetPost("Some", BudgetPost(0, 100, day, sourceIds = setOf(bank, cash), currency = "USD")).id()
        val one = store.addBudgetPost("One", BudgetPost(0, 100, day, sourceIds = setOf(card), currency = "USD")).id()
        val lunch = store.addTransaction(expense(bank).copy(outsideBudgets = setOf(some, one))).id()
        fun sources(post: Long) = book.ledger.budgets.first { it.id == post }.sourceIds
        assertSame(book, LedgerStore(database).run { load(); this.book.value!! })

        assertIs<SaveResult.Saved>(store.mergeSource(cash, bank))
        assertEquals(setOf(bank), sources(some))
        // Not every source, which would be a surprise.
        assertIs<SaveResult.Saved>(store.deleteSource(card))
        assertEquals(emptySet(), sources(one))
        assertIs<SaveResult.Saved>(store.deleteBudgetPost(one))
        assertEquals(setOf(some), book.ledger.transactions.first { it.id == lunch }.outsideBudgets)
        assertSame(book, LedgerStore(database).run { load(); this.book.value!! })
    }

    @Test
    fun `merging moves everything, and the balance is what was in both`() = runBlocking {
        val old = store.addSource("Old", 1_000).id()
        val bank = store.addSource("Bank", -300).id()
        val cash = store.addSource("Cash").id()
        val lunch = store.addTransaction(expense(old, 120), Details("Lunch")).id()
        store.addTransaction(Transaction(0, 500, Direction.TRANSFER, old, day, toSourceId = bank))
        store.addTransaction(Transaction(0, 50, Direction.TRANSFER, cash, day, toSourceId = old))
        val loan = store.addTransaction(Transaction(0, 70, Direction.EXPENSE, old, day, Kind.LENT), Details(person = "Sam")).id()
        store.addTransaction(Transaction(0, 20, Direction.INCOME, bank, day, Kind.REPAYMENT, loanId = loan))
        val both = book.ledger.balance(old) + book.ledger.balance(bank)
        val worth = book.ledger.netWorth()

        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.mergeSource(old, old))
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.mergeSource(old, 99))
        assertEquals(SaveResult.Saved(bank), store.mergeSource(old, bank))
        assertEquals(both, book.ledger.balance(bank))
        assertEquals(worth, book.ledger.netWorth())
        assertEquals(setOf(bank, cash), book.sourceNames.keys)
        assertEquals("Lunch", book.details.getValue(lunch).notes)
        // The transfer between the two is gone, the one from cash isn't.
        assertEquals(listOf(cash to bank), book.ledger.transactions.filter { it.toSourceId != null }.map { it.sourceId to it.toSourceId })
        assertSame(book, reloaded())
    }

    @Test
    fun `a corrected balance is right, and neither income nor spending`() = runBlocking {
        val bank = store.addSource("Bank", 1_000).id()
        store.addTransaction(expense(bank, 100))
        store.correctBalance(bank, 750, day)
        assertEquals(750, book.ledger.balance(bank))
        store.correctBalance(bank, 1_234, day)
        assertEquals(1_234, book.ledger.balance(bank))
        val before = book.ledger.transactions.size
        store.correctBalance(bank, 1_234, day)
        assertEquals(before, book.ledger.transactions.size)
        assertEquals(listOf(0L, 100L), listOf(book.ledger.total(Direction.INCOME), book.ledger.total(Direction.EXPENSE)))
        assertSame(book, reloaded())
    }

    @Test
    fun `decimals can be changed as long as nothing is rounded`() = runBlocking {
        store.load()
        store.chooseCurrency("IDR", 0)
        val bank = store.addSource("Bank", 100_000).id()
        store.addBudgetPost("Life", BudgetPost(0, 50_000, day))
        val lunch = store.addTransaction(expense(bank, 1_200)).id()
        assertTrue(store.setDecimals(4))
        assertEquals(4, book.settings!!.decimals)
        assertEquals(listOf(9_880_000L, 5_000_000L, 120_000L), book.ledger.run { listOf(balance(bank), budgets.single().limit, transactions.single().amount) })
        assertSame(book, reloaded())
        assertTrue(store.setDecimals(0))
        assertEquals(988, book.ledger.balance(bank))

        assertTrue(store.setDecimals(2))
        store.updateTransaction(book.ledger.transactions.single().copy(amount = 1_250), Details())
        assertEquals(false, store.setDecimals(0))
        assertTrue(store.setDecimals(1))
        assertEquals(125, book.ledger.transactions.single { it.id == lunch }.amount)
        // Too large to get more.
        store.addTransaction(expense(bank, calculation.Ledger.MAX_AMOUNT / 10))
        assertEquals(false, store.setDecimals(3))
        assertEquals(1, book.settings!!.decimals)
        assertSame(book, reloaded())
    }

    @Test
    fun `a currency stored without decimals gets them, and every amount keeps its value`() = runBlocking {
        fun SQLiteDatabase.fill(decimals: Int) {
            addLunch()
            execSQL("INSERT INTO budget_posts (id, name, spendingLimit, startDate, cycle, rule) VALUES (4, 'Life', 900, '2026-12-01', 'MONTHLY', 'EVERY')")
            execSQL("UPDATE transactions SET budgetPostId = 4")
            execSQL("INSERT INTO settings (id, currency, decimals, countLoansInTotals) VALUES (1, 'IDR', $decimals, 1)")
        }
        val rupiah = updatedFrom(6) { it.fill(decimals = 0) }
        assertEquals(Settings("IDR", 2, countLoansInTotals = true), rupiah.settings)
        assertEquals(38_000, rupiah.ledger.balance(3))
        assertEquals(90_000, rupiah.ledger.budgets.single().limit)
        assertEquals(12_000, rupiah.ledger.transactions.single().amount)
        // The budget counts it without having it assigned now.
        assertNull(rupiah.ledger.transactions.single().budgetPostId)
        assertEquals(12_000, rupiah.ledger.budgetSpent(4, rupiah.ledger.budgets.single().periodOn(LocalDate.parse("2026-12-24"))!!))
        // Everything was in the one currency there was.
        assertEquals(listOf("IDR", "IDR"), listOf(rupiah.ledger.sources.single().currency, rupiah.ledger.budgets.single().currency))
        assertEquals(38_000, rupiah.sum { it.netWorth() })
        // Already had them.
        assertEquals(380, updatedFrom(6) { it.fill(decimals = 2) }.ledger.balance(3))
    }

    @Test
    fun `data from version 1 is kept`() = runBlocking {
        val migrated = updatedFrom(1) { it.addLunch() }
        assertEquals(380, migrated.ledger.balance(3))
        assertEquals(Details("Lunch"), migrated.details[7])
        assertNull(migrated.settings)
    }

    @Test
    fun `data of version 8 gets the currency it was in`() = runBlocking {
        val migrated = updatedFrom(8) {
            it.addLunch()
            it.execSQL("INSERT INTO settings (id, currency, decimals, countLoansInTotals) VALUES (1, 'IDR', 2, 0)")
            it.execSQL("INSERT INTO found_payments (app, appName, text, amount, income, date, time) VALUES ('a', 'A', 'Rp5', '5', 0, '2026-12-24', 1)")
        }
        assertEquals("IDR", migrated.currencyOf(3))
        assertEquals(listOf("IDR"), migrated.currencies)
        assertEquals(380, migrated.sum { it.netWorth() })
        assertNull(migrated.ledger.transactions.single().arrived)
        val database = Room.databaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>(), "old.db").setDriver(AndroidSQLiteDriver()).build()
        assertEquals(listOf("IDR", "", ""), database.paymentDao().all().single().run { listOf(currency, account, category) })
        database.close()
    }

    @Test
    fun `person and schedule are dropped when the kind no longer has them`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val id = store.addTransaction(
            Transaction(0, 100, Direction.EXPENSE, bank, day, Kind.LENT), Details("Trip", "Sam"),
        ).id()
        store.updateTransaction(
            book.ledger.transactions.single().copy(kind = Kind.DEFAULT),
            book.details.getValue(id).copy(repeat = Repeat.startingOn(day, RepeatEvery.DAY)),
        )
        assertEquals(Details("Trip"), book.details.getValue(id))
    }

    @Test
    fun `a paid bill counts on the day it was paid`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val bill = store.addTransaction(
            Transaction(0, 70, Direction.EXPENSE, bank, day, Kind.UPCOMING, dueDate = day.plusDays(3), paid = false),
        ).id()
        assertEquals(0, book.ledger.balance(bank))
        store.payBill(bill, day.plusDays(5))
        assertEquals(-70, book.ledger.balance(bank))
        val paid = book.ledger.transactions.single()
        assertEquals(listOf(day.plusDays(5), day.plusDays(3)), listOf(paid.date, paid.dueDate))
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.payBill(99, day))
        assertSame(book, reloaded())
    }

    @Test
    fun `a time is kept, and is about when something was paid`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val evening = LocalTime.of(19, 30)
        val lunch = store.addTransaction(expense(bank), Details("Lunch", time = evening)).id()
        val bill = store.addTransaction(
            Transaction(0, 100, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false),
            Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH), time = evening),
        ).id()
        // It isn't paid yet.
        assertNull(book.details.getValue(bill).time)
        store.payBill(bill, day, LocalTime.of(8, 5))
        assertEquals(LocalTime.of(8, 5), book.details.getValue(bill).time)
        assertNull(book.details.getValue(book.ledger.transactions.maxOf { it.id }).time)
        val again = LedgerStore(database).apply { load() }.book.value!!
        assertEquals(listOf(evening, LocalTime.of(8, 5), null), again.ledger.transactions.map { again.details[it.id]?.time })
        assertEquals(evening, again.details.getValue(lunch).time)
    }

    @Test
    fun `several are deleted together or not at all`() = runBlocking {
        val bank = store.addSource("Bank", 1_000).id()
        val lunch = store.addTransaction(expense(bank, 100)).id()
        val loan = store.addTransaction(Transaction(0, 300, Direction.EXPENSE, bank, day, Kind.LENT), Details(person = "Sam")).id()
        val repaid = store.addTransaction(Transaction(0, 50, Direction.INCOME, bank, day, Kind.REPAYMENT, loanId = loan)).id()
        val other = store.addTransaction(expense(bank, 7)).id()
        val before = book
        // Without its repayment, the loan can't go, and then the lunch stays as well.
        assertEquals(SaveResult.Refused(Refusal.LOAN_HAS_REPAYMENTS), store.deleteTransactions(setOf(lunch, loan)))
        assertEquals(before, book)
        assertEquals(4, LedgerStore(database).run { load(); this.book.value!!.ledger.transactions.size })

        assertIs<SaveResult.Saved>(store.deleteTransactions(setOf(lunch, loan, repaid)))
        assertEquals(listOf(other), book.ledger.transactions.map { it.id })
        assertEquals(setOf(other), book.details.keys)
        assertEquals(993, book.ledger.balance(bank))
        assertSame(book, LedgerStore(database).run { load(); this.book.value!! })
    }

    @Test
    fun `only something new from today gets the time by itself`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val now = LocalTime.of(14, 5)
        suspend fun save(transaction: Transaction, details: Details = Details()): LocalTime? {
            val id = store.saveDraft(transaction to details, day, now).id()
            return book.details.getValue(id).time
        }
        assertEquals(now, save(expense(bank)))
        assertEquals(LocalTime.of(9, 0), save(expense(bank), Details(time = LocalTime.of(9, 0))))
        assertNull(save(expense(bank).copy(date = day.minusDays(1))))
        assertNull(save(Transaction(0, 100, Direction.EXPENSE, bank, day, Kind.UPCOMING, dueDate = day, paid = false)))
        // Changing an old one says nothing about when it was.
        val old = store.addTransaction(expense(bank)).id()
        assertNull(save(book.ledger.transactions.first { it.id == old }.copy(amount = 5)))
    }

    @Test
    fun `data of version 10 is kept and has no times`() = runBlocking {
        val migrated = updatedFrom(10) { it.addLunch() }
        assertEquals(Details("Lunch"), migrated.details[7])
    }

    @Test
    fun `data of version 12 is kept, and budgets leave nothing out`() = runBlocking {
        val migrated = updatedFrom(12) {
            it.addLunch()
            it.execSQL("INSERT INTO budget_posts (id, name, spendingLimit, startDate, cycle, rule, currency) VALUES (3, 'Life', 500, '2026-01-01', 'MONTHLY', 'EVERY', 'IDR')")
        }
        assertEquals(Details("Lunch"), migrated.details[7])
        val life = migrated.ledger.budgets.single()
        assertEquals(null, life.sourceIds)
        assertTrue(migrated.ledger.transactions.all { it.outsideBudgets.isEmpty() && life.takes(it) })
    }

    @Test
    fun `paying a subscription adds the next bill, once`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val january = store.addTransaction(
            Transaction(0, 1_299, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false),
            Details(notes = "Films", repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        // Time alone adds nothing, however late it is.
        store.addDueRepeats(day.plusYears(1))
        assertEquals(1, book.ledger.transactions.size)

        store.payBill(january, day.plusDays(2))
        repeat(2) { store.payBill(january, day.plusDays(2)) }
        val february = book.ledger.transactions.last()
        assertEquals(2, book.ledger.transactions.size)
        assertEquals("2027-02-28", february.dueDate.toString())
        assertEquals(false, february.paid)
        assertEquals("Films", book.details.getValue(february.id).notes)
        assertEquals(-1_299, book.ledger.balance(bank))

        // Through the form, and back on the original day.
        store.updateTransaction(february.copy(paid = true), book.details.getValue(february.id))
        assertEquals("2027-03-31", book.ledger.transactions.last().dueDate.toString())
        assertEquals(1, book.details.values.count { it.repeat != null })
        assertSame(book, reloaded())
    }

    /** Last month's salary slip says nothing about this month. */
    @Test
    fun `an attachment stays with its own transaction`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val slip = Attachment("Slip.pdf", Attachment.PDF, "0123456789abcdef".repeat(4), 5)
        val repeat = Repeat.startingOn(day, RepeatEvery.MONTH)
        val salary = store.addTransaction(Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING), Details(repeat = repeat, attachments = listOf(slip))).id()
        store.skip(salary, repeat.next)
        store.addDueRepeats(day.plusMonths(3))
        val bill = store.addTransaction(
            Transaction(0, 50, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false), Details(repeat = repeat, attachments = listOf(slip)),
        ).id()
        store.payBill(bill, day)
        assertEquals(6, book.ledger.transactions.size)
        assertEquals(setOf(salary, bill), book.details.filterValues { it.attachments == listOf(slip) }.keys)
        assertEquals(setOf(salary, bill), reloaded().details.filterValues { it.attachments.isNotEmpty() }.keys)
    }

    @Test
    fun `a subscription bill can be skipped, or end the subscription`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val january = store.addTransaction(
            Transaction(0, 1_299, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false),
            Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        assertTrue(book.canKeepRepeating(january))
        store.deleteTransaction(january, keepRepeating = true)
        val february = book.ledger.transactions.single()
        assertEquals("2027-02-28", february.dueDate.toString())

        store.deleteTransaction(february.id)
        assertTrue(book.ledger.transactions.isEmpty())
        assertSame(book, reloaded())
    }

    @Test
    fun `a skipped subscription bill is replaced by the next one, and never two at once`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val january = store.addTransaction(
            Transaction(0, 1_299, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false),
            Details(notes = "Films", repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        val skip = book.skip(january)!!
        assertEquals(Skip(day, LocalDate.parse("2027-02-28")), skip)
        val february = store.skip(january, skip.date).id()
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.skip(january, skip.date))
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.skip(february, skip.date))

        val bill = book.openBills.single()
        assertEquals("2027-02-28", bill.dueDate.toString())
        assertEquals("Films", book.details.getValue(bill.id).notes)
        // January stays, on the day it was due, and has no schedule any more.
        assertEquals(listOf(january, february), book.ledger.transactions.map { it.id })
        assertEquals(Details("Films", skipped = true), book.details.getValue(january))
        assertEquals(day, book.ledger.transactions.first().date)
        assertNull(book.skip(january))
        assertEquals(0, book.ledger.balance(bank))
        // Back on the original day, and paying goes on as before.
        assertEquals("2027-03-31", book.skip(february)!!.next.toString())
        store.payBill(february, LocalDate.parse("2027-02-28"))
        assertEquals("2027-03-31", book.ledger.transactions.last().dueDate.toString())
        assertNull(book.skip(february))
        assertSame(book, reloaded())
    }

    @Test
    fun `the next date of a repeating transaction is skipped, and what was recorded stays`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val january = store.addTransaction(
            Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING), Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        val skip = book.skip(january)!!
        assertEquals(Skip(LocalDate.parse("2027-02-28"), LocalDate.parse("2027-03-31")), skip)
        store.skip(january, skip.date)
        val skipped = book.ledger.transactions.last()
        assertEquals(listOf(skip.date, skip.date), listOf(skipped.date, skipped.dueDate))
        assertTrue(book.isSkipped(skipped))
        assertEquals(emptyList(), book.openBills)
        assertEquals(900, book.ledger.balance(bank))
        // A second tap on the same question changes nothing.
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.skip(january, skip.date))
        store.addDueRepeats(LocalDate.parse("2027-03-30"))
        assertEquals(listOf(day, skip.date), book.ledger.transactions.map { it.date })
        store.addDueRepeats(LocalDate.parse("2027-03-31"))
        assertEquals(listOf(day, skip.date, LocalDate.parse("2027-03-31")), book.ledger.transactions.map { it.date })
        assertEquals(1_800, book.ledger.balance(bank))
        // Only the newest one has a next date.
        assertNull(book.skip(january))
        assertSame(book, reloaded())
    }

    @Test
    fun `what was skipped can be paid after all, without another bill`() = runBlocking {
        val bank = store.addSource("Bank").id()
        suspend fun skipped(): Long {
            val bill = store.addTransaction(
                Transaction(0, 100, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false), Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
            ).id()
            store.skip(bill, day)
            return bill
        }
        val opened = skipped()
        assertTrue(book.goesOnElsewhere(opened))
        store.reopen(opened)
        // The next bill has the schedule, and a second one would bill everything twice.
        assertTrue(book.goesOnElsewhere(opened))
        assertEquals(listOf(false), book.details.filter { it.value.repeat != null }.map { book.goesOnElsewhere(it.key) })
        assertEquals(listOf(day, LocalDate.parse("2027-02-28")), book.openBills.map { it.dueDate })
        assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.reopen(opened))
        store.payBill(opened, day)
        // Or directly, with the switch in its form.
        val paid = skipped()
        store.updateTransaction(book.ledger.transactions.first { it.id == paid }.copy(paid = true), book.details.getValue(paid))
        assertEquals(Details(), book.details.getValue(paid))
        assertEquals(-200, book.ledger.balance(bank))
        assertEquals(4, book.ledger.transactions.size)
        assertSame(book, reloaded())
    }

    @Test
    fun `a transfer that repeats can be skipped, and what the user does most stays`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val cash = store.addSource("Cash").id()
        val saving = store.addTransaction(
            Transaction(0, 500, Direction.TRANSFER, bank, day, Kind.REPEATING, toSourceId = cash), Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        store.addTransaction(Transaction(0, 5, Direction.EXPENSE, cash, day))
        store.skip(saving, book.skip(saving)!!.date)
        assertEquals(listOf(-500L, 495L), listOf(bank, cash).map(book.ledger::balance))
        assertEquals(cash, book.usualSource())
    }

    @Test
    fun `data of version 13 is kept, and nothing is skipped`() = runBlocking {
        val migrated = updatedFrom(13) { it.addLunch() }
        assertEquals(Details("Lunch"), migrated.details[7])
    }

    @Test
    fun `only what goes on by itself can be skipped`() = runBlocking {
        val bank = store.addSource("Bank").id()
        val once = store.addTransaction(Transaction(0, 100, Direction.EXPENSE, bank, day, Kind.UPCOMING, dueDate = day, paid = false)).id()
        val ended = store.addTransaction(Transaction(0, 100, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false)).id()
        listOf(once, ended, 99L).forEach {
            assertNull(book.skip(it))
            assertEquals(SaveResult.Refused(Refusal.NOT_FOUND), store.skip(it, day))
        }
        assertEquals(2, book.ledger.transactions.size)
    }

    @Test
    fun `ids are not used again after a delete`() = runBlocking {
        val first = store.addSource("Old").id()
        store.deleteSource(first)
        assertNotEquals(first, store.addSource("New").id())
    }

    @Test
    fun `changes made at the same time are all kept`() = runBlocking {
        val bank = store.addSource("Bank").id()
        List(50) { async { store.addTransaction(expense(bank, 1)) } }.awaitAll()
        assertEquals(-50, book.ledger.balance(bank))
        assertSame(book, reloaded())
    }

    /** Most random changes are refused, some after part of them was already written. */
    @Test
    fun `memory and database stay the same through random changes`() = runBlocking {
        val random = Random(1)
        var saved = 0
        var refused = 0
        fun id() = random.nextLong(1, 9)
        fun maybeId() = if (random.nextBoolean()) null else id()
        fun rule() = when (random.nextInt(5)) {
            3, 4 -> CategoryRule.Chosen
            0 -> CategoryRule.Every
            1 -> CategoryRule.Only(setOf(id()))
            else -> CategoryRule.Except(setOf(id()))
        }
        fun transaction(id: Long): Transaction {
            val kind = Kind.entries.random(random)
            val bill = kind == Kind.UPCOMING || kind == Kind.SUBSCRIPTION
            val direction = when (kind) {
                Kind.LENT -> Direction.EXPENSE
                Kind.BORROWED -> Direction.INCOME
                else -> Direction.entries.random(random)
            }
            return Transaction(
                id, random.nextLong(0, 50), direction, id(), day.plusDays(random.nextLong(60)), kind, maybeId(),
                toSourceId = if (direction == Direction.TRANSFER) id() else null,
                loanId = if (kind == Kind.REPAYMENT) id() else null,
                budgetPostId = if (direction == Direction.EXPENSE) maybeId() else null,
                dueDate = if (bill) day else null,
                paid = !bill || random.nextBoolean(),
            )
        }
        fun details() = Details("n${random.nextInt()}", "p", time = LocalTime.of(random.nextInt(24), random.nextInt(60)).takeIf { random.nextBoolean() }, repeat = Repeat.startingOn(day, RepeatEvery.entries.random(random)))

        repeat(1_500) { step ->
            val result = when (random.nextInt(14)) {
                0 -> store.addSource("s$step", random.nextLong(100))
                1 -> store.updateSource(id(), "s$step", random.nextLong(100))
                2 -> store.deleteSource(id())
                3 -> store.addCategory("c$step")
                4 -> store.renameCategory(id(), "c$step")
                5 -> store.deleteCategory(id(), random.nextBoolean())
                6 -> store.addBudgetPost("b$step", BudgetPost(0, random.nextLong(3), day, rule = rule()))
                7 -> store.updateBudgetPost("b$step", BudgetPost(id(), random.nextLong(3), day, rule = rule()))
                8 -> store.deleteBudgetPost(id(), random.nextBoolean())
                9 -> store.deleteTransaction(id(), random.nextBoolean())
                10 -> store.updateTransaction(transaction(id()), details())
                else -> store.addTransaction(transaction(0), details())
            }
            if (result is SaveResult.Saved) saved++ else refused++
            if (step % 10 == 0) assertSame(book, reloaded())
        }
        assertSame(book, reloaded())
        println("Random changes: $saved saved, $refused refused, ${book.ledger.transactions.size} transactions left")
        assertTrue(saved > 200 && refused > 200)
    }

    private fun assertSame(expected: Book, actual: Book) {
        fun Book.content() = listOf(
            ledger.sources, ledger.categories, ledger.budgets, ledger.transactions,
            sourceNames, categoryNames, budgetPostNames, details, settings,
        )
        assertEquals(expected.content(), actual.content())
    }
}
