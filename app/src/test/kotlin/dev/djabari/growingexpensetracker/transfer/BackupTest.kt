package dev.djabari.growingexpensetracker.transfer

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.FakeDesk
import dev.djabari.growingexpensetracker.ai.Wish
import dev.djabari.growingexpensetracker.ai.follow
import dev.djabari.growingexpensetracker.ai.forBackup
import dev.djabari.growingexpensetracker.ai.layout
import dev.djabari.growingexpensetracker.ai.needsUser
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.data.attachments
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val databases = mutableListOf<AppDatabase>()
    private val day = LocalDate.parse("2027-01-31")

    private fun database() = Room
        .inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver()).build().also { databases += it }

    @AfterTest
    fun close() = databases.forEach { it.close() }

    private fun SaveResult.id() = (this as SaveResult.Saved).id
    private fun Book.content() = listOf(
        ledger.sources, ledger.categories, ledger.budgets, ledger.transactions, sourceNames, categoryNames, budgetPostNames, details, settings,
    )

    private fun read(csv: String) = Backup.read(Csv.read(csv)!!)

    private val phone = AttachmentStore(File(ApplicationProvider.getApplicationContext<Context>().filesDir, "phone"))
    private val slip = phone.add("Slip gaji é, \"Jan\".pdf", Attachment.PDF, bytesOf("slip"))!!
    private val photo = phone.add("=1+1.jpg", Attachment.JPEG, bytesOf("photo"))!!

    /** Some of everything, with names that are hard to write down. */
    private suspend fun fill(store: LedgerStore) {
        store.load()
        store.chooseCurrency("USD", 2)
        store.setCountLoansInTotals(true)
        store.deleteSource(store.addSource("Gone").id()) // So the IDs don't start at 1.
        val bank = store.addSource("=SUM(A1:A9)", 100_050).id()
        val cash = store.addSource("Cash, \"small\"", -250).id()
        val food = store.addCategory("Food\nand drinks").id()
        val other = store.addCategory("'quoted").id()
        store.addBudgetPost("-Life-", BudgetPost(0, 50_000, day, day.plusYears(1), BudgetCycle.YEARLY, CategoryRule.Except(setOf(other))))
        val picked = store.addBudgetPost("Trip", BudgetPost(0, 9, day, day.plusDays(5), BudgetCycle.ONCE, CategoryRule.Chosen)).id()
        val only = store.addBudgetPost("Only", BudgetPost(0, 5, day, rule = CategoryRule.Only(setOf(food, other)), sourceIds = setOf(bank, cash))).id()
        store.addBudgetPost("Nothing", BudgetPost(0, 5, day, sourceIds = emptySet()))
        store.addTransaction(Transaction(0, 77, Direction.EXPENSE, cash, day, categoryId = food, outsideBudgets = setOf(only)))
        store.addTransaction(Transaction(0, 1_299, Direction.EXPENSE, bank, day, categoryId = food, budgetPostId = picked), Details(notes = "+1; \"a\", b\r\nc", time = LocalTime.of(9, 5)))
        store.addTransaction(Transaction(0, 500, Direction.TRANSFER, bank, day, toSourceId = cash))
        val loan = store.addTransaction(Transaction(0, 300, Direction.EXPENSE, cash, day, Kind.LENT), Details(person = "@Sam")).id()
        store.addTransaction(Transaction(0, 100, Direction.INCOME, cash, day, Kind.REPAYMENT, loanId = loan))
        store.addTransaction(Transaction(0, 900, Direction.INCOME, bank, day, Kind.REPEATING), Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH), attachments = listOf(slip, photo)))
        store.addDueRepeats(day.plusMonths(2))
        val films = store.addTransaction(
            Transaction(0, 1_099, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false),
            Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        store.payBill(films, day)
        val next = store.book.value!!.openBills.single()
        store.skip(next.id, next.dueDate!!)
    }

    @Test
    fun `an export restores everything on another phone`() = runBlocking {
        val old = LedgerStore(database()).also { fill(it) }.book.value!!
        val card = ComponentSpec("life", ComponentType.BUDGET_CARD, budget = ItemRef.Item(Entity.BUDGET, old.budgetPostNames.keys.first()))
        val basic = layout(ReadyLayout.BASIC)
        val spec = basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = it.components + card) else it })
        val csv = Backup.export(old, spec)

        val import = assertIs<BackupResult.Ready>(read(Csv.decode(Csv.encode(csv)))).import
        assertEquals(old.content(), import.book.content())
        assertEquals(spec, import.spec)
        assertEquals(csv, Backup.export(import.book, import.spec))

        // The database holds the same.
        val sqlite = SqliteFile(ApplicationProvider.getApplicationContext<Context>().cacheDir)
        val bytes = sqlite.write(Backup.tables(old, spec))
        assertTrue(SqliteFile.isOne(bytes))
        val tables = sqlite.read(bytes, ForeignDatabase.TABLES + Backup.TABLES)!!
        assertFalse(ForeignDatabase.isOne(tables))
        assertEquals("=SUM(A1:A9)", tables.getValue("sources").first()["name"])
        val again = assertIs<BackupResult.Ready>(Backup.read(Backup.fromTables(tables)!!)).import
        assertEquals(old.content(), again.book.content())
        assertEquals(spec, again.spec)

        val phone = database()
        val store = LedgerStore(phone).apply { load() }
        val interfaces = InterfaceStore(phone).apply { load() }
        interfaces.replaceWith(import, store)
        assertEquals(old.content(), store.book.value!!.content())
        assertEquals(old.content(), LedgerStore(phone).run { load(); book.value!!.content() })
        assertEquals(spec, InterfaceStore(phone).run { load(); saved.value!!.spec })
        // The app goes on normally, with new IDs.
        val before = store.book.value!!.sourceNames.keys
        assertFalse(store.addSource("New").id() in before)
    }

    @Test
    fun `an automatic backup is a database that restores everything`() = runBlocking {
        val old = LedgerStore(database()).also { fill(it) }.book.value!!
        val folder = ApplicationProvider.getApplicationContext<Context>().cacheDir
        val spec = layout(ReadyLayout.BASIC)
        val shake = listOf(Wish(AppSetting.SHAKE, "on"))
        val bytes = Backup.content(old, spec, shake, folder, phone).file()
        assertTrue(SqliteFile.isOne(bytes))
        val import = assertIs<BackupResult.Ready>(Backup.read(Backup.fromTables(SqliteFile(folder).read(bytes, Backup.TABLES)!!)!!)).import
        assertEquals(old.content(), import.book.content())
        assertEquals(spec, import.spec)
        assertEquals(shake, import.settings)
        assertEquals(emptyList(), folder.listFiles().orEmpty().filter { it.name.startsWith("transfer") })
    }

    @Test
    fun `an export with attachments is one file that has them all`() = runBlocking {
        val old = LedgerStore(database()).also { fill(it) }.book.value!!
        assertEquals(listOf(slip, photo), old.attachments)
        val folder = ApplicationProvider.getApplicationContext<Context>().cacheDir
        val file = File(folder, "export.zip")
        file.outputStream().use { Archive.write(SqliteFile(folder).write(Backup.tables(old, null)), old, phone, it) }
        assertEquals(
            listOf("expense-tracker.sqlite", "attachments/${slip.fileName}", "attachments/${photo.fileName}"), ZipFile(file).use { zip -> zip.entries().toList().map { it.name } },
        )

        val archive = Archive.open(file)!!
        val import = assertIs<BackupResult.Ready>(Backup.read(Backup.fromTables(SqliteFile(folder).read(archive.database, Backup.TABLES)!!)!!)).import
        assertEquals(old.content(), import.book.content())
        val new = AttachmentStore(File(folder, "new phone"))
        assertEquals(Answer.Good(setOf(slip.hash, photo.hash)), archive.find(import.book.attachments))
        assertNull(archive.fetch(import.book.attachments, new) {})
        assertEquals(listOf("slip", "photo"), listOf(slip, photo).map { textOf(new.read(it)!!) })

        // Without one of them, only that one is left out.
        val without = import.book.withoutAttachments(setOf(slip.hash))
        assertEquals(listOf(photo), without.attachments)
        assertEquals(old.details.mapValues { it.value.copy(attachments = emptyList()) }, without.details.mapValues { it.value.copy(attachments = emptyList()) })

        // Other files, and one that was cut off.
        file.writeBytes(file.readBytes().dropLast(40).toByteArray())
        assertNull(Archive.open(file))
        file.outputStream().use { ZipOutputStream(it).use { zip -> zip.putNextEntry(ZipEntry("xl/workbook.xml")) } }
        assertNull(Archive.open(file))
    }

    @Test
    fun `an attachment with another path is refused`() = runBlocking {
        val csv = Backup.export(LedgerStore(database()).also { fill(it) }.book.value!!, null)
        val broken = assertIs<BackupResult.Broken>(read(csv.replace(slip.hash, "../../databases/expenses.db")))
        assertEquals(BackupResult.Problem.BAD_VALUE to "attachments", broken.problem to broken.detail)
    }

    /** The names of the layout come back exactly. The dot of an import becomes a hyphen. */
    @Test
    fun `a backup has no special characters of its own`() = runBlocking {
        val store = LedgerStore(database())
        store.load()
        store.chooseCurrency("IDR", 0)
        val bank = store.addSource("Bank").id()
        val coffee = store.addCategory("Food · Coffee").id()
        store.addTransaction(Transaction(0, 45_000, Direction.EXPENSE, bank, day, categoryId = coffee), Details(notes = "Latte · with Rani"))
        val basic = layout(ReadyLayout.BASIC)
        val spec = basic.copy(screens = basic.screens.map { it.copy(title = "${it.title} · 🍜") })
        val csv = Backup.export(store.book.value!!, spec)
        assertEquals(emptyList(), csv.filter { it.code > 127 }.toList())
        val import = assertIs<BackupResult.Ready>(read(Csv.decode(Csv.encode(csv)))).import
        assertEquals(spec, import.spec)
        assertEquals(listOf("Food - Coffee"), import.book.categoryNames.values.toList())
        assertEquals(listOf("Latte - with Rani"), import.book.details.values.map { it.notes })
    }

    @Test
    fun `the settings come along, and older versions don't mind`() = runBlocking {
        val book = LedgerStore(database()).also { fill(it) }.book.value!!
        val desk = FakeDesk(
            AppSetting.SHAKE to "on", AppSetting.REMINDERS to "on", AppSetting.REMINDER_TIME to "18:00", AppSetting.GEMINI_NANO to "off", AppSetting.FOLDER_BACKUP_EVERY to "week",
            AppSetting.DECIMALS to "0", AppSetting.COUNT_LOANS to "on",
        )
        val settings = desk.forBackup()
        val csv = Backup.export(book, null, settings)
        val import = assertIs<BackupResult.Ready>(read(csv)).import
        // What is off isn't there, and what belongs to the amounts is in its own column.
        assertEquals(listOf("folder_backup_every week", "reminders on", "reminder_time 18:00", "shake on"), import.settings.map { "${it.setting.name.lowercase()} ${it.value}" })
        assertEquals(book.content(), import.book.content())
        assertEquals(csv, Backup.export(import.book, null, import.settings))
        val sqlite = SqliteFile(ApplicationProvider.getApplicationContext<Context>().cacheDir)
        val tables = sqlite.read(sqlite.write(Backup.tables(book, null, settings)), Backup.TABLES)!!
        assertEquals(import.settings, assertIs<BackupResult.Ready>(Backup.read(Backup.fromTables(tables)!!)).import.settings)
        // Without them, the file is what it was.
        assertEquals(Csv.read(csv)!!.rows.drop(2), Csv.read(Backup.export(book, null))!!.rows.drop(2))
        assertEquals(Csv.read(csv)!!.rows[1][1], Csv.read(Backup.export(book, null))!!.rows[1][1])

        // On a new phone, what needs the user waits for them, and the rest is there.
        val phone = FakeDesk(AppSetting.SHAKE to "off", AppSetting.REMINDERS to "off", AppSetting.REMINDER_TIME to "09:00")
        assertEquals(listOf("FOLDER_BACKUP_EVERY", "REMINDERS"), import.settings.filter(phone::needsUser).map { it.setting.name })
        phone.follow(import.settings)
        assertEquals(listOf("REMINDER_TIME 18:00", "SHAKE on"), phone.written)
    }

    @Test
    fun `settings that make no sense are left out, not the data`() {
        fun settings(json: String) = assertIs<BackupResult.Ready>(
            read("record,id,name,date,amount,decimals,count_loans,notes\nsettings,1,USD,,,2,false,\"${json.replace("\"", "\"\"")}\"\nsource,1,Bank,2026-12-01,0,,,"),
        ).import.settings.map { "${it.setting} ${it.value}" }
        assertEquals(listOf("SHAKE on"), settings("""{"shake":"on","reminder_time":"25:00","reminders":"off","decimals":"4","lock":"on","something":"new","gemini_nano":{"a":1}}"""))
        listOf("", "[]", "{", "text", """{"shake":null}""").forEach { assertEquals(emptyList(), settings(it), it) }
    }

    /** An older version would ignore what it doesn't know and show other totals, so it has to refuse the file. */
    @Test
    fun `only a file that needs a newer version says so`() = runBlocking {
        val store = LedgerStore(database()).apply { load(); chooseCurrency("USD", 2) }
        val bank = store.addSource("Bank").id()
        val life = store.addBudgetPost("Life", BudgetPost(0, 5, day)).id()
        fun version() = Csv.read(Backup.export(store.book.value!!, null))!!.rows[1][1]
        val lunch = store.addTransaction(Transaction(0, 77, Direction.EXPENSE, bank, day)).id()
        assertEquals("1", version())
        store.addSource("Yen", currency = "JPY")
        assertEquals("2", version())
        store.updateTransaction(store.book.value!!.ledger.transactions.first { it.id == lunch }.copy(outsideBudgets = setOf(life)), Details())
        assertEquals("3", version())
        val gym = store.addTransaction(
            Transaction(0, 9, Direction.EXPENSE, bank, day, Kind.SUBSCRIPTION, dueDate = day, paid = false), Details(repeat = Repeat.startingOn(day, RepeatEvery.MONTH)),
        ).id()
        assertEquals("3", version())
        store.skip(gym, day)
        assertEquals("4", version())
    }

    @Test
    fun `a time can come from a spreadsheet or be missing`() {
        fun time(text: String) = read(
            "record,id,name,date,amount,direction,kind,source_id,paid,decimals,count_loans,time\nsettings,1,USD,,,,,,,2,false,\nsource,1,Bank,2026-12-01,0,,,,,,,\n" +
                "transaction,1,,2026-12-24,5,expense,default,1,true,,,$text",
        )
        fun read(text: String) = assertIs<BackupResult.Ready>(time(text)).import.book.details.values.singleOrNull()?.time
        assertEquals(listOf(LocalTime.of(9, 5), LocalTime.of(9, 5), LocalTime.of(21, 5), LocalTime.of(0, 5), null), listOf("09:05", "9:05:00", "9:05 PM", "12:05 AM", "").map(::read))
        listOf("soon", "25:00", "13:05 PM").forEach { assertIs<BackupResult.Broken>(time(it), it) }
    }

    @Test
    fun `importing replaces what was there and forgets old items in the layout`() = runBlocking {
        val database = database()
        val store = LedgerStore(database).also { fill(it) }
        val interfaces = InterfaceStore(database).apply { load() }
        val basic = layout(ReadyLayout.BASIC)
        val card = ComponentSpec("bank", ComponentType.TRANSACTION_LIST, source = ItemRef.Item(Entity.SOURCE, store.book.value!!.sourceNames.keys.first()))
        interfaces.save(basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = it.components + card) else it }), store.book.value!!)

        val file = ForeignFile(Csv.read("date,amount\n2026-01-01,-5\n2026-01-02,7")!!, store.book.value!!.settings!!)
        val new = file.convert(file.guess())!!.book
        interfaces.replaceWith(Import(new, null), store)
        assertEquals(new.content(), store.book.value!!.content())
        assertEquals(ItemRef.AskUser, interfaces.saved.value!!.spec!!.screens[0].components.last().source)
    }

    @Test
    fun `text that looks like a formula is made harmless`() = runBlocking {
        val csv = Backup.export(LedgerStore(database()).also { fill(it) }.book.value!!, null)
        val cells = Csv.read(csv)!!.rows.drop(1).flatten()
        assertContains(cells, "'=SUM(A1:A9)")
        assertTrue(cells.none { it.startsWith("=") || it.startsWith("@") || it.startsWith("+") })
    }

    @Test
    fun `a spreadsheet may change the separators`() = runBlocking {
        val old = LedgerStore(database()).also { fill(it) }.book.value!!
        val rows = Csv.read(Backup.export(old, null))!!.rows
        val amount = rows[0].indexOf("amount")
        val german = rows.joinToString("\n") { row ->
            row.mapIndexed { i, cell -> "\"${(if (i == amount) cell.replace('.', ',') else cell).replace("\"", "\"\"")}\"" }.joinToString(";")
        }
        assertEquals(old.content(), assertIs<BackupResult.Ready>(read(german)).import.book.content())
    }

    @Test
    fun `a damaged file is refused with its line`() = runBlocking {
        val good = Csv.read(Backup.export(LedgerStore(database()).also { fill(it) }.book.value!!, null))!!.rows
        fun broken(record: String, column: String, value: String): BackupResult.Broken {
            val index = good.indexOfLast { it[0] == record }
            val rows = good.mapIndexed { i, row -> if (i == index) row.toMutableList().also { it[good[0].indexOf(column)] = value } else row }
            val table = Csv.read(Csv.write(rows))!!
            val result = assertIs<BackupResult.Broken>(Backup.read(table), "$record $column $value")
            if (result.line != null) assertEquals(table.lines[index], result.line, "$record $column")
            return result
        }
        listOf(
            Triple("transaction", "date", "31.01.2027"), Triple("transaction", "amount", "1.234"), Triple("transaction", "amount", ""),
            Triple("transaction", "kind", "gift"), Triple("transaction", "paid", "maybe"), Triple("transaction", "source_id", "Bank"),
            Triple("transaction", "repeat_next", "2020-01-01"), Triple("source", "name", " "), Triple("budget", "rule", "some"),
            Triple("settings", "name", "XYZ"), Triple("settings", "decimals", "99"), Triple("source", "record", "wallet"),
        ).forEach { (record, column, value) ->
            val result = broken(record, column, value)
            assertEquals(BackupResult.Problem.BAD_VALUE, result.problem, "$record $column")
            assertEquals(column, result.detail)
        }
        assertEquals(BackupResult.Problem.BREAKS_RULE, broken("transaction", "source_id", "999").problem)
        assertEquals(BackupResult.Problem.BREAKS_RULE, broken("transaction", "id", good.first { it[0] == "transaction" }[1]).problem)
        assertEquals(BackupResult.Problem.TOO_NEW, broken("settings", "id", "5").problem)
        assertEquals(BackupResult.Problem.MISSING_SETTINGS, (read(Csv.write(good.filter { it[0] != "settings" })) as BackupResult.Broken).problem)
        assertFalse(Backup.isBackup(Csv.read("date,amount\n1,2")!!))
        assertNotEquals(0, good.size)
    }

    /** Someone could prepare a file that freezes the app, and would do so again at every start. */
    @Test
    fun `a file with absurd numbers or dates is refused`() {
        val columns = "record,id,name,date,amount,direction,kind,paid,source_id,repeat_every,repeat_start,repeat_next,currency,rate,decimals,count_loans"
        fun read(amount: String = "5", date: String = "2026-12-01", next: String = "2026-12-02", rate: String = "16000") = Backup.read(
            Csv.read(
                "$columns\nsettings,1,USD,,,,,,,,,,,,2,false\nsource,1,Bank,,0,,,,,,,,,,,\nrate,,USD,2026-12-01,,,,,,,,,IDR,$rate,,\n" +
                    "transaction,1,,$date,$amount,expense,repeating,true,1,day,$date,$next,,,,",
            )!!,
        )
        fun refused(column: String, result: BackupResult) = assertEquals(column, assertIs<BackupResult.Broken>(result).detail)
        assertIs<BackupResult.Ready>(read())
        listOf("1e999999999", "1e-999999999", "1e2147483647", "1".repeat(100_000)).forEach {
            refused("rate", read(rate = it))
            refused("amount", read(amount = it))
        }
        refused("date", read(date = "-999999999-01-01", next = "-999999999-01-02"))
        // Every day since then would become a transaction.
        refused("repeat_next", read(date = "0001-01-01", next = "0001-01-02"))
    }

    /** Files from before budgets counted by category. */
    @Test
    fun `an expense in an older file isn't assigned to a budget that counts by itself`() {
        val file = "record,id,name,date,amount,direction,kind,paid,source_id,budget_id,cycle,rule,decimals,count_loans\nsettings,1,USD,,,,,,,,,,2,false\n" +
            "source,1,Bank,,0,,,,,,,,,\nbudget,3,Life,2026-12-01,50,,,,,,monthly,every,,\ntransaction,1,,2026-12-05,12.5,expense,default,true,1,3,,,,"
        val ledger = assertIs<BackupResult.Ready>(Backup.read(Csv.read(file)!!)).import.book.ledger
        assertEquals(null, ledger.transactions.single().budgetPostId)
        assertEquals(1_250, ledger.budgetSpent(3, ledger.budgets.single().periodOn(LocalDate.parse("2026-12-05"))!!))
    }

    @Test
    fun `a file from a phone that knew no decimals keeps its amounts and gets them`() {
        val file = "record,id,name,amount,decimals,count_loans\nsettings,1,IDR,,0,false\nsource,1,Bank,45000,,\nsource,2,Cash,12.5,,"
        val book = assertIs<BackupResult.Ready>(Backup.read(Csv.read(file)!!)).import.book
        assertEquals(2, book.settings!!.decimals)
        assertEquals(listOf(4_500_000L, 1_250L), book.ledger.sources.map { it.openingBalance })
    }
}
