package dev.djabari.growingexpensetracker.transfer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetCycle
import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.Settings
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The files are real databases with the tables and columns of the app in CSV_FORMAT.md, as far as they are read. */
@RunWith(RobolectricTestRunner::class)
class ForeignDatabaseTest {
    private val folder = ApplicationProvider.getApplicationContext<Context>().cacheDir

    private class File46(val database: SQLiteDatabase) {
        init {
            listOf(
                "wallets (wallet_pk TEXT PRIMARY KEY, name TEXT, \"order\" INTEGER, currency TEXT, decimals INTEGER DEFAULT 2)",
                "categories (category_pk TEXT PRIMARY KEY, name TEXT, \"order\" INTEGER, income INTEGER, main_category_pk TEXT)",
                "transactions (transaction_pk TEXT PRIMARY KEY, paired_transaction_fk TEXT, name TEXT, amount REAL, note TEXT, category_fk TEXT, " +
                    "sub_category_fk TEXT, wallet_fk TEXT, date_created INTEGER, original_date_due INTEGER, income INTEGER, period_length INTEGER, " +
                    "reoccurrence INTEGER, type INTEGER, paid INTEGER, skip_paid INTEGER DEFAULT 0, shared_reference_budget_pk TEXT, " +
                    "objective_fk TEXT, objective_loan_fk TEXT, shared_key TEXT, budget_fks_exclude TEXT)",
                "budgets (budget_pk TEXT PRIMARY KEY, name TEXT, amount REAL, start_date INTEGER, end_date INTEGER, wallet_fks TEXT, category_fks TEXT, " +
                    "category_fks_exclude TEXT, income INTEGER DEFAULT 0, archived INTEGER DEFAULT 0, added_transactions_only INTEGER DEFAULT 0, " +
                    "period_length INTEGER, reoccurrence INTEGER, \"order\" INTEGER, wallet_fk TEXT DEFAULT '0', budget_transaction_filters TEXT)",
                "category_budget_limits (category_limit_pk TEXT, category_fk TEXT, budget_fk TEXT, amount REAL)",
                "objectives (objective_pk TEXT PRIMARY KEY, type INTEGER, name TEXT, amount REAL, income INTEGER)",
                "app_settings (settings_pk INTEGER, settings_j_s_o_n TEXT)",
            ).forEach { database.execSQL("CREATE TABLE $it") }
        }

        fun add(table: String, vararg values: Pair<String, Any?>) = database.execSQL(
            "INSERT INTO $table (${values.joinToString { "\"${it.first}\"" }}) VALUES (${values.joinToString { "?" }})", values.map { it.second }.toTypedArray(),
        )
        fun wallet(key: String, name: String, currency: String? = "idr") = add("wallets", "wallet_pk" to key, "name" to name, "order" to key.toInt(), "currency" to currency)
        fun category(key: String, name: String, main: String? = null) = add("categories", "category_pk" to key, "name" to name, "order" to 0, "main_category_pk" to main)
        fun transaction(
            key: String, amount: Double, day: String, category: String = "1", wallet: String = "0", name: String = "", paid: Boolean = true, vararg more: Pair<String, Any?>,
        ) = add(
            "transactions", "transaction_pk" to key, "amount" to amount, "date_created" to seconds(day), "category_fk" to category, "wallet_fk" to wallet,
            "name" to name, "income" to if (amount > 0) 1 else 0, "paid" to if (paid) 1 else 0,
            *(if (more.any { it.first == "note" }) more else arrayOf("note" to "", *more)),
        )
    }

    private fun file(fill: File46.() -> Unit): ByteArray {
        val file = File.createTempFile("other", ".sql", folder).also { it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { File46(it).fill() }
        return file.readBytes().also { file.delete() }
    }

    private fun read(zone: ZoneId = ZoneOffset.UTC, fill: File46.() -> Unit): ForeignDatabaseResult {
        val bytes = file(fill)
        assertTrue(SqliteFile.isOne(bytes))
        val tables = SqliteFile(folder).read(bytes, ForeignDatabase.TABLES + Backup.TABLES)!!
        assertTrue(ForeignDatabase.isOne(tables))
        return ForeignDatabase(tables, zone).read(null)!!
    }

    private fun File46.basics() {
        wallet("0", "Bank")
        wallet("1", "Cash")
        category("0", "Balance Correction")
        category("1", "Food")
        category("2", "Salary")
    }

    private val ForeignDatabaseResult.book get() = import.book
    private fun ForeignDatabaseResult.balances() = book.sourceNames.entries.associate { it.value to book.ledger.balance(it.key) }

    @Test
    fun `accounts, categories, notes and starting balances`() {
        val result = read {
            basics()
            category("3", "Coffee", main = "1")
            transaction("a", 1_000_000.5, "2026-01-01", category = "0")
            transaction("b", -25_000.25, "2026-01-02", name = "Lunch", more = arrayOf("note" to "with Sam"))
            transaction("c", -10_000.0, "2026-01-03", more = arrayOf("sub_category_fk" to "3"))
            transaction("d", 500.0, "2026-01-04", category = "0")
        }
        val (book, ledger) = result.book to result.book.ledger
        assertEquals(Settings("IDR", 2), book.settings)
        assertEquals(mapOf("Bank" to 96_550_025L, "Cash" to 0L), result.balances())
        assertEquals(100_000_050, ledger.sources.first().openingBalance)
        assertEquals(listOf(Kind.DEFAULT, Kind.DEFAULT, Kind.CORRECTION), ledger.transactions.map { it.kind })
        assertEquals(listOf("Food", "Food · Coffee", null), ledger.transactions.map { book.categoryNames[it.categoryId] })
        assertEquals("Lunch · with Sam", book.details.getValue(1).notes)
        assertEquals(setOf("Food", "Food · Coffee", "Salary"), book.categoryNames.values.toSet())
        assertEquals(mapOf(ForeignRemark.SUBCATEGORIES to listOf("Coffee")), result.remarks)
        assertEquals(emptyList(), result.different)
    }

    @Test
    fun `a day is that of the phone, not of UTC`() {
        val late: File46.() -> Unit = {
            basics()
            add("transactions", "transaction_pk" to "a", "amount" to -1.0, "category_fk" to "1", "wallet_fk" to "0", "paid" to 1, "date_created" to seconds("2026-01-01") + 20 * 3600)
        }
        assertEquals(LocalDate.parse("2026-01-01"), read(fill = late).book.ledger.transactions.single().date)
        assertEquals(LocalDate.parse("2026-01-02"), read(ZoneId.of("Asia/Jakarta"), late).book.ledger.transactions.single().date)
        fun time(zone: ZoneId) = read(zone, late).book.details.values.single().time
        assertEquals(listOf(23, 6), listOf("UTC", "Asia/Jakarta").map { time(ZoneId.of(it))!!.hour })
        // Only the day was known.
        assertNull(time(ZoneId.of("Etc/GMT-1")))
    }

    @Test
    fun `two lines of a transfer become one`() {
        val result = read {
            basics()
            transaction("open", 100.0, "2026-01-01", category = "0")
            // Paired by key, and an older one that only has the same note a second later.
            transaction("in", 30.0, "2026-01-05", category = "0", wallet = "1")
            transaction("out", -30.0, "2026-01-05", category = "0", more = arrayOf("paired_transaction_fk" to "in"))
            transaction("old out", -5.0, "2026-01-06", category = "0", more = arrayOf("note" to "Transferred Balance\nBank → Cash"))
            transaction("old in", 5.0, "2026-01-06", category = "0", wallet = "1", more = arrayOf("note" to "Transferred Balance\nBank → Cash"))
        }
        val transfers = result.book.ledger.transactions
        assertEquals(listOf(Direction.TRANSFER to 3_000L, Direction.TRANSFER to 500L), transfers.map { it.direction to it.amount })
        assertEquals(mapOf("Bank" to 6_500L, "Cash" to 3_500L), result.balances())
        assertEquals(0, result.book.ledger.sources.last().openingBalance)
    }

    @Test
    fun `loans are open or settled, and long ones are paid back in parts`() {
        val result = read {
            basics()
            add("objectives", "objective_pk" to "g", "type" to 1, "name" to "Sam", "amount" to 100.0, "income" to 1)
            transaction("lent", -10.0, "2026-01-01", name = "Ann", more = arrayOf("type" to 3))
            // There, it is marked as unpaid once it is settled.
            transaction("settled", 20.0, "2026-01-02", name = "Ben", paid = false, more = arrayOf("type" to 4))
            transaction("one", -60.0, "2026-01-03", more = arrayOf("objective_loan_fk" to "g"))
            transaction("two", -40.0, "2026-01-04", more = arrayOf("objective_loan_fk" to "g"))
            transaction("back", 75.0, "2026-01-05", more = arrayOf("objective_loan_fk" to "g"))
        }
        val ledger = result.book.ledger
        val open = ledger.transactions.filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.associate { t ->
            "${result.book.details.getValue(t.id).person} ${t.amount}" to ledger.outstanding(t.id)
        }
        assertEquals(mapOf("Ann 1000" to 1_000L, "Ben 2000" to 0L, "Sam 6000" to 0L, "Sam 4000" to 2_500L), open)
        assertEquals(-3_500, result.balances()["Bank"])
        assertEquals(emptyList(), result.different)
    }

    @Test
    fun `bills keep their due date and how often they repeat`() {
        val result = read {
            basics()
            transaction("a", -50.0, "2026-03-05", name = "Films", paid = false, more = arrayOf("type" to 1, "reoccurrence" to 3, "period_length" to 1))
            transaction("b", -50.0, "2026-02-07", name = "Films", more = arrayOf("type" to 1, "reoccurrence" to 3, "period_length" to 1, "original_date_due" to seconds("2026-02-05")))
            transaction("c", -70.0, "2026-04-01", name = "Insurance", paid = false, more = arrayOf("type" to 2, "reoccurrence" to 3, "period_length" to 3))
            transaction("d", -9.0, "2026-04-02", paid = false, more = arrayOf("type" to 0))
            transaction("e", -8.0, "2026-04-01", name = "Gym", paid = false, more = arrayOf("type" to 1, "reoccurrence" to 3, "period_length" to 1, "skip_paid" to 1, "original_date_due" to seconds("2026-04-03")))
            transaction("f", 900.0, "2026-04-04", category = "2", paid = false, more = arrayOf("type" to 2, "reoccurrence" to 2, "period_length" to 1))
        }
        val bills = result.book.ledger.transactions.associateBy { "${it.dueDate}" }
        assertEquals(setOf("2026-02-05", "2026-03-05", "2026-04-01", "2026-04-02", "2026-04-03", "2026-04-04"), bills.keys)
        assertEquals(LocalDate.parse("2026-02-07"), bills.getValue("2026-02-05").date)
        assertEquals(listOf(true, false), listOf("2026-02-05", "2026-03-05").map { bills.getValue(it).paid })
        fun repeat(due: String) = result.book.details.getValue(bills.getValue(due).id).repeat
        assertEquals(RepeatEvery.MONTH to LocalDate.parse("2026-04-05"), repeat("2026-03-05")!!.let { it.every to it.next })
        assertEquals(RepeatEvery.WEEK, repeat("2026-04-04")!!.every)
        assertNull(repeat("2026-04-01"))
        // Skipped on the 1st, and listed when it was due.
        val gym = bills.getValue("2026-04-03")
        assertEquals(gym.dueDate, gym.date)
        assertEquals(Details("Gym", skipped = true), result.book.details.getValue(gym.id))
        assertEquals(4, result.book.openBills.size)
        assertEquals(mapOf(ForeignRemark.INTERVALS to listOf("Insurance")), result.remarks)
        assertEquals(-5_000, result.balances()["Bank"])
    }

    @Test
    fun `budgets keep their period and what they count`() {
        val result = read {
            basics()
            category("3", "Coffee", main = "1")
            fun budget(key: String, name: String, period: Int?, vararg more: Pair<String, Any?>) = add(
                "budgets", "budget_pk" to key, "name" to name, "amount" to 100.0, "start_date" to seconds("2026-01-25"), "end_date" to seconds("2026-02-10"),
                "period_length" to 1, "reoccurrence" to period, "order" to key.toInt(), *more,
            )
            budget("1", "Food", 3, "category_fks" to "[\"1\"]")
            budget("2", "Rest", 4, "category_fks_exclude" to "[\"1\"]", "wallet_fks" to "[\"0\"]")
            budget("3", "Trip", 0, "added_transactions_only" to 1)
            budget("4", "Weekly", 2)
            budget("5", "Old", 3, "archived" to 1)
            budget("6", "Earn", 3, "income" to 1)
            add("category_budget_limits", "category_limit_pk" to "x", "budget_fk" to "1", "amount" to 5.0)
            transaction("a", -5.0, "2026-01-26", more = arrayOf("shared_reference_budget_pk" to "3"))
        }
        val budgets = result.book.ledger.budgets.associateBy { result.book.budgetPostNames.getValue(it.id) }
        fun names(rule: CategoryRule) = rule.mentioned.map { result.book.categoryNames.getValue(it) }.toSet()
        assertEquals(setOf("Food", "Rest", "Trip"), budgets.keys)
        assertEquals(BudgetCycle.MONTHLY to setOf("Food", "Food · Coffee"), budgets.getValue("Food").let { it.cycle to names(it.rule) })
        assertTrue(budgets.getValue("Rest").rule is CategoryRule.Except)
        assertEquals(BudgetCycle.YEARLY, budgets.getValue("Rest").cycle)
        assertEquals(BudgetCycle.ONCE to LocalDate.parse("2026-02-10"), budgets.getValue("Trip").let { it.cycle to it.end })
        assertEquals(budgets.getValue("Trip").id, result.book.ledger.transactions.single().budgetPostId)
        assertEquals(
            mapOf(
                ForeignRemark.BUDGET_PERIODS to listOf("Weekly"), ForeignRemark.ARCHIVED_BUDGETS to listOf("Old"), ForeignRemark.INCOME_BUDGETS to listOf("Earn"),
                ForeignRemark.CATEGORY_LIMITS to listOf(""), ForeignRemark.SUBCATEGORIES to listOf("Coffee"),
            ),
            result.remarks,
        )
    }

    /** Every way in which the other app keeps an expense out of a budget. */
    @Test
    fun `a budget leaves out what it left out in the other app`() {
        val result = read {
            basics()
            wallet("9", "Savings")
            category("3", "Coffee", main = "1")
            fun budget(key: String, name: String, vararg more: Pair<String, Any?>) = add(
                "budgets", "budget_pk" to key, "name" to name, "amount" to 100.0, "start_date" to seconds("2026-01-01"), "period_length" to 1, "reoccurrence" to 3,
                "order" to key.toInt(), *more,
            )
            budget("1", "Usual")
            budget("2", "Strict", "budget_transaction_filters" to "[]")
            budget("3", "One account", "wallet_fks" to "[\"9\"]", "budget_transaction_filters" to "[5]")
            budget("4", "Picked", "added_transactions_only" to 1)
            budget("5", "With income", "budget_transaction_filters" to "[0,2,4]")
            budget("6", "Food", "category_fks" to "[\"1\"]")
            add("objectives", "objective_pk" to "g", "type" to 0, "name" to "Trip", "amount" to 500.0, "income" to 0)
            transaction("a", -1.0, "2026-01-05")
            transaction("b", -2.0, "2026-01-05", more = arrayOf("budget_fks_exclude" to "[\"1\",\"6\"]"))
            transaction("c", -4.0, "2026-01-05", more = arrayOf("shared_reference_budget_pk" to "4"))
            transaction("d", -8.0, "2026-01-05", more = arrayOf("objective_fk" to "g"))
            transaction("e", -16.0, "2026-01-05", wallet = "9")
            transaction("f", -32.0, "2026-02-05", category = "1", more = arrayOf("sub_category_fk" to "3", "budget_fks_exclude" to "[\"1\"]"))
        }
        val ledger = result.book.ledger
        fun spent(name: String, day: String) = ledger.budgets.first { result.book.budgetPostNames.getValue(it.id) == name }
            .let { ledger.budgetSpent(it.id, it.periodOn(LocalDate.parse(day))!!) / 100 }
        assertEquals(
            mapOf("Usual" to 29L, "Strict" to 19L, "One account" to 16L, "Picked" to 4L, "With income" to 31L, "Food" to 29L),
            result.book.budgetPostNames.values.associateWith { spent(it, "2026-01-10") },
        )
        assertEquals(listOf(0L, 32L), listOf("Usual", "Food").map { spent(it, "2026-02-10") })
        assertEquals(63_00L, ledger.total(Direction.EXPENSE))
        assertEquals(listOf("With income"), result.remarks[ForeignRemark.BUDGET_FILTERS])
        assertEquals(emptyList(), result.differentBudgets)
    }

    @Test
    fun `a budget that can't be the same is named`() {
        val result = read {
            basics()
            fun budget(key: String, name: String, filters: String) = add(
                "budgets", "budget_pk" to key, "name" to name, "amount" to 100.0, "start_date" to seconds("2026-01-01"), "period_length" to 1, "reoccurrence" to 3,
                "order" to key.toInt(), "budget_transaction_filters" to filters,
            )
            budget("1", "Net", "[0,2,4]")
            budget("2", "Usual", "[5]")
            transaction("a", -10.0, "2026-01-05")
            transaction("b", 4.0, "2026-02-05")
        }
        // In February, the other app shows less than nothing spent.
        assertEquals(listOf("Net"), result.differentBudgets)
        assertEquals(emptyList(), result.different)
    }

    @Test
    fun `accounts keep their currency, and the rates in the file are used`() {
        val result = read {
            wallet("0", "Bank")
            wallet("1", "Dollars", "usd")
            wallet("2", "Euros", "eur")
            category("1", "Food")
            add("app_settings", "settings_pk" to 0, "settings_j_s_o_n" to """{"selectedWalletPk":"0","cachedCurrencyExchange":{"idr":16000.5,"usd":1,"btc":0.00001},"customCurrencyAmounts":{"eur":0.9}}""")
            wallet("3", "Coins", "btc")
            transaction("c", -2.0, "2026-01-01", wallet = "3")
            transaction("d", -160_000.0, "2026-01-02", "0", more = arrayOf("paired_transaction_fk" to "e"))
            transaction("e", 10.0, "2026-01-02", "0", "1", more = arrayOf("paired_transaction_fk" to "d"))
            transaction("a", -2.0, "2026-01-01", wallet = "1")
            transaction("b", -2.0, "2026-01-01", wallet = "2")
        }
        val book = result.book
        assertEquals(mapOf("Bank" to -16_000_000L, "Dollars" to 800L, "Euros" to -200L), result.balances())
        assertEquals(listOf("IDR", "USD", "EUR"), book.currencies)
        assertEquals(emptyList(), result.different)
        assertEquals(1_000L, book.ledger.transactions.single { it.direction == Direction.TRANSFER }.arrived)
        assertEquals(mapOf(ForeignRemark.UNKNOWN_CURRENCY to listOf("Coins")), result.remarks)
        assertEquals("16000.5", book.rates.rate("USD", "IDR")!!.toPlainString())
        // Someone entered this one there, so it stays when newer rates come.
        assertEquals(listOf("USD" to "EUR"), book.rates.own.map { it.from to it.to })
        assertEquals(-16_000_000L + 12_800_400 - 3_555_667, book.sum { it.netWorth() })
    }

    @Test
    fun `an amount that is too large is only left out itself`() {
        val result = read {
            basics()
            transaction("a", -1e15, "2026-01-01", name = "Typo")
            transaction("b", -1.0, "2026-01-02")
        }
        assertEquals(listOf(100L), result.book.ledger.transactions.map { it.amount })
        assertEquals(listOf("Typo"), result.remarks[ForeignRemark.NOT_ACCEPTED])
        // The user is told that this balance isn't the same.
        assertEquals(listOf("Bank"), result.different)
    }

    /** Whatever is in the file, every account ends with what the other app shows: the sum of everything marked as paid. */
    @Test
    fun `absurd numbers and dates in a prepared file do no harm`() {
        val result = read {
            basics()
            transaction("1", -50.0, "2026-12-01")
            transaction("2", -1e300, "2026-12-01")
            transaction("3", Double.NEGATIVE_INFINITY, "2026-12-01")
            transaction("4", -70.0, "2026-12-01")
            database.execSQL("UPDATE transactions SET date_created = 9223372036854775807 WHERE transaction_pk = '4'")
        }
        // Too large ones are left out. A date that can't be is like none.
        assertEquals(setOf(50_00L, 70_00L), result.book.ledger.transactions.map { it.amount }.toSet())

        val bill = read {
            basics()
            transaction("1", -50.0, "2026-12-01", paid = false, more = arrayOf("type" to 1, "period_length" to 1, "reoccurrence" to 1))
            database.execSQL("UPDATE transactions SET date_created = 9223372036854775807")
        }.book
        assertEquals(1, bill.details.values.count { it.repeat != null })
    }

    @Test
    fun `balances are always those of the other app`() {
        repeat(150) { seed ->
            val random = Random(seed)
            val expected = mutableMapOf("0" to 0L, "1" to 0L, "2" to 0L)
            val result = read {
                basics()
                wallet("2", "Savings")
                category("3", "Coffee", main = "1")
                add("objectives", "objective_pk" to "lent", "type" to 1, "name" to "Sam", "amount" to 9.0, "income" to 1)
                add("objectives", "objective_pk" to "owed", "type" to 1, "name" to "Kim", "amount" to 9.0, "income" to 0)
                add("objectives", "objective_pk" to "goal", "type" to 0, "name" to "Bike", "amount" to 9.0, "income" to 1)
                repeat(40) { i ->
                    val cents = random.nextLong(-5_000, 5_000)
                    val wallet = "${random.nextInt(3)}"
                    val day = "2026-0${random.nextInt(1, 7)}-1${random.nextInt(10)}"
                    val paid = random.nextInt(4) > 0
                    val type = listOf(null, null, 0, 1, 2, 3, 4).random(random)
                    // A loan has the sign of its type.
                    val amount = if (type == 3) -kotlin.math.abs(cents) else if (type == 4) kotlin.math.abs(cents) else cents
                    val category = "${random.nextInt(4)}".takeIf { type != 3 && type != 4 } ?: "1"
                    val pair = if (category == "0" && random.nextBoolean()) "t${random.nextInt(40)}" else null
                    transaction(
                        "t$i", amount / 100.0, day, category, wallet, "Item $i", paid,
                        "type" to type, "paired_transaction_fk" to pair, "reoccurrence" to random.nextInt(5), "period_length" to random.nextInt(1, 3),
                        "skip_paid" to random.nextInt(2),
                        "note" to if (random.nextBoolean()) "Bank → Cash" else "",
                        "objective_loan_fk" to if (type == null && category != "0") listOf(null, "lent", "owed").random(random) else null,
                        "objective_fk" to listOf(null, "goal").random(random),
                    )
                    if (paid) expected[wallet] = expected.getValue(wallet) + amount
                }
            }
            assertEquals(listOf("0", "1", "2").map(expected::get), result.balances().values.toList(), "seed $seed")
            assertEquals(emptyList(), result.different, "seed $seed")
            assertNull(result.remarks[ForeignRemark.NOT_ACCEPTED], "seed $seed")
            // What was imported can be exported and imported again.
            val again = Backup.read(Csv.read(Backup.export(result.book, null))!!)
            assertEquals(result.book.ledger.transactions, assertNotNull(again as? BackupResult.Ready, "seed $seed: $again").import.book.ledger.transactions)
        }
    }

    @Test
    fun `a broken file is refused and nothing stays in the cache`() {
        val good = file { basics() }
        val broken = good.copyOf().also { for (i in 100 until it.size) it[i] = 7 }
        assertNull(SqliteFile(folder).read(broken, ForeignDatabase.TABLES))
        assertNull(SqliteFile(folder).read("SQLite format 3".toByteArray(), ForeignDatabase.TABLES))
        assertEquals(emptyList(), folder.listFiles().orEmpty().filter { it.name.startsWith("transfer") }.map { it.name })
    }

    private companion object {
        fun seconds(day: String) = LocalDate.parse(day).atTime(3, 0).toEpochSecond(ZoneOffset.UTC)
    }
}
