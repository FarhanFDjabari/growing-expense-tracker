package dev.djabari.growingexpensetracker.assistant

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.Destination
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.ai.id
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.LayoutPart
import dev.djabari.growingexpensetracker.spec.LayoutScreen
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.of
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AssistantTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder<AppDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private val store = LedgerStore(database)
    private val payments = PaymentInbox(database, context.getSharedPreferences("payments", Context.MODE_PRIVATE)) { listOf("IDR") }
    private var time = LocalDateTime.parse("2026-12-30T12:00:00")
    private val today = time.toLocalDate()
    private val offered = mutableListOf<Boolean>()
    /** Not right after an installation. */
    private val knowsTheApp = MutableStateFlow(true)
    private var shown: Transaction? = null
    private var changed: SettingChange? = null
    private var layoutShown = false
    private var locked = false
    private val settings = mutableMapOf(AppSetting.REMINDERS to "off", AppSetting.REMINDER_TIME to "09:00", AppSetting.SHAKE to "off", AppSetting.DECIMALS to "2")
    private val desk = object : SettingsDesk {
        override fun read(setting: AppSetting) = settings[setting]
        override suspend fun write(setting: AppSetting, value: String): Boolean {
            // Fewer than an amount has.
            if (setting == AppSetting.DECIMALS) return false
            settings[setting] = value
            return true
        }
    }

    private val interfaces = InterfaceStore(database)
    private val layouts = object : Layouts {
        override fun read(layout: ReadyLayout) = InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText())
        override fun words() = mapOf("Bills" to "Tagihan")
    }
    private val layout get() = interfaces.saved.value!!.spec!!
    private fun start() = layout.screen("home")!!.components.map { part -> part.id }

    private val functions = object : FunctionList {
        override val isAvailable = true
        override suspend fun offer(on: Boolean) {
            knowsTheApp.first { it }
            offered += on
        }
    }
    private val notifier = object : AssistantNotifier {
        override val name = "Assistant"
        override fun show(added: Transaction, book: Book) {
            shown = added
        }
        override fun hide(id: Long) {
            if (shown?.id == id) shown = null
        }
        override fun show(change: SettingChange) {
            changed = change
        }
        override fun showLayout() {
            layoutShown = true
        }
        override fun hideLayout() {
            layoutShown = false
        }
        override fun hide(setting: AppSetting) {
            if (changed?.setting == setting) changed = null
        }
    }

    /** A new one is what there is after Android has stopped the app. */
    private fun assistant() = Assistant(context.getSharedPreferences("assistant", Context.MODE_PRIVATE), store, payments, desk, interfaces, layouts, functions, notifier, { locked }, CoroutineScope(Dispatchers.Unconfined)) { time }
    private val expense = AssistantEntry("45000", Direction.EXPENSE, "lunch", account = "cash")
    private val book get() = store.book.value!!
    private fun only() = book.ledger.transactions.single()
    private fun Reply.why() = assertIs<Reply.Refused>(this, message).why
    private suspend fun SaveResult.id() = assertIs<SaveResult.Saved>(this).id

    @AfterTest
    fun close() = database.close()

    private fun test(block: suspend (Assistant) -> Unit) = runBlocking {
        store.load()
        store.chooseCurrency("IDR", 2)
        store.addSource("BCA", 987_654_321)
        store.addSource("Cash", 0)
        store.addCategory("Food")
        block(assistant().apply { turn(true) })
    }

    @Test
    fun `nothing works before the user turns it on`() = test {
        it.turn(false)
        assertEquals(List(7) { Reply.Why.OFF }, listOf(it.showPart("budgets", null, null, null).why(), it.hidePart("budgets", null).why(), it.chooseLayout("full").why(), it.add(expense).why(), it.undo().why(), it.change("shake", "on").why(), it.open("bills").why()))
        assertTrue(book.ledger.transactions.isEmpty())
        assertEquals(listOf(true, false), offered)
        assertFalse(assistant().isOn.value)
    }

    @Test
    fun `a payment is recorded with the names the user said`() = test {
        val reply = it.add(expense.copy(category = "food", account = "cash", date = today.minusDays(1)))
        val added = only()
        assertEquals(4_500_000 to Direction.EXPENSE, added.amount.toInt() to added.direction)
        assertEquals(listOf("Cash", "Food", "lunch"), listOf(book.sourceNames[added.sourceId], book.categoryNames[added.categoryId], book.details[added.id]!!.notes))
        assertEquals(today.minusDays(1), added.date)
        assertEquals("Recorded: expense of 45000 IDR, \"lunch\", on 2026-12-29.", assertIs<Reply.Done>(reply).message)
        assertEquals(added, shown)
    }

    /** What an assistant hears may go to a server. */
    @Test
    fun `it never hears a balance or a name that the user didn't say`() = test {
        it.add(expense)
        val replies = listOf(
            it.add(expense.copy(account = null)), it.add(expense.copy(account = "Mandiri")), it.add(expense.copy(category = "Hobby")), it.add(expense.copy(currency = "USD")), it.add(expense.copy(amount = "-1")), it.undo(), it.undo(),
        ).map { reply -> reply.message }
        listOf("BCA", "Cash", "Food", "9876", "9,876").forEach { secret -> assertTrue(replies.none { reply -> secret in reply }, "$secret in $replies") }
        assertTrue("used last" in replies[0], replies[0])
        assertTrue(replies.none { reply -> "Mandiri" in reply || "Hobby" in reply })
    }

    @Test
    fun `an unclear account or category waits in the app to be checked`() = test {
        val money = Money.of(book)
        fun waiting() = TransactionDraft.of(payments.found.value.first(), null, book, money, today)
        assertTrue("Not recorded yet" in it.add(expense.copy(account = "Mandiri", category = "food")).message)
        assertEquals("45000, lunch, food, Mandiri", payments.found.value.single().text)
        // What was clear is filled in, and the account is for the user to choose.
        assertEquals(listOf(null, "Food", "lunch"), waiting().let { draft -> listOf(draft.sourceId, book.categoryNames[draft.categoryId], draft.notes) })

        // Two could be meant.
        store.addSource("Card BCA")
        store.addSource("Card Mega")
        time = time.plusMinutes(1)
        it.add(expense.copy(account = "card"))
        time = time.plusMinutes(1)
        it.add(expense.copy(account = "cash", category = "Hobby"))
        assertEquals("Cash" to null, waiting().let { draft -> book.sourceNames[draft.sourceId] to draft.categoryId })
        assertEquals(3, payments.found.value.size)
        assertTrue(book.ledger.transactions.isEmpty())
        assertNull(shown)
    }

    @Test
    fun `with several accounts and none used yet, it asks for one`() = test {
        it.add(expense.copy(account = null))
        assertEquals(1, payments.found.value.size)
        assertTrue(book.ledger.transactions.isEmpty())
    }

    @Test
    fun `undo takes back the one that waits, and not an older one`() = test {
        it.add(expense)
        it.add(expense.copy(account = "Mandiri"))
        assertIs<Reply.Done>(it.undo())
        assertTrue(payments.found.value.isEmpty())
        assertEquals(1, book.ledger.transactions.size)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertEquals(1, book.ledger.transactions.size)
        // The user has settled it in the app.
        it.add(expense.copy(account = "Mandiri"))
        payments.settle(payments.found.value.single().id)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertEquals(1, book.ledger.transactions.size)
    }

    @Test
    fun `a category the user names counts more than what they did before`() = test {
        val other = store.addCategory("Fun").id()
        store.addTransaction(Transaction(0, 1, Direction.EXPENSE, book.sourceNames.keys.last(), today, categoryId = other), Details("lunch"))
        it.add(expense)
        assertEquals("Fun", book.categoryNames[shown!!.categoryId])
        it.add(expense.copy(category = "food"))
        assertEquals("Food", book.categoryNames[shown!!.categoryId])
    }

    @Test
    fun `a currency or amount that can't be records nothing`() = test {
        assertEquals(Reply.Why.NOT_FOUND, it.add(expense.copy(currency = "usd")).why())
        listOf("0", "-5", "", "45k", "45.000", "45,000", "1e9", "NaN", "9".repeat(15), "9".repeat(40)).forEach { amount -> assertEquals(Reply.Why.INVALID, it.add(expense.copy(amount = amount)).why(), "$amount") }
        assertTrue(book.ledger.transactions.isEmpty())
        assertNull(shown)
        store.addSource("Dollars", 0, "USD")
        it.add(AssistantEntry("12.1", Direction.INCOME, account = "dollars", currency = "usd"))
        assertEquals(listOf(1_210L, "USD"), only().let { added -> listOf(added.amount, book.currencyOf(added)) })
    }

    @Test
    fun `an app that isn't set up says so`() = runBlocking {
        val assistant = assistant().apply { turn(true) }
        assertEquals(Reply.Why.NOT_READY, assistant.add(expense).why())
        store.chooseCurrency("IDR", 0)
        assertEquals(Reply.Why.NOT_READY, assistant.add(expense).why())
    }

    @Test
    fun `only the last payment is taken back, once`() = test {
        it.add(expense)
        it.add(expense.copy(notes = "coffee"))
        // Also after the app was started again.
        assertIs<Reply.Done>(assistant().undo())
        assertEquals("lunch", book.details[only().id]!!.notes)
        assertNull(shown)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertEquals(1, book.ledger.transactions.size)
    }

    @Test
    fun `an old or changed payment isn't taken back by the assistant, but by the user`() = test {
        it.add(expense)
        time = time.plusMinutes(61)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())

        it.add(expense)
        val id = book.ledger.transactions.maxOf { added -> added.id }
        store.updateTransaction(book.ledger.transactions.first { added -> added.id == id }.copy(amount = 1), Details("changed"))
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertEquals(2, book.ledger.transactions.size)
        it.undoByUser(id)
        assertEquals("lunch", book.details[only().id]!!.notes)
        it.undoByUser(id)
        assertEquals(1, book.ledger.transactions.size)
    }

    @Test
    fun `every notification takes back its own payment`() = test {
        it.add(expense)
        val first = only().id
        it.add(expense.copy(notes = "coffee"))
        it.add(expense.copy(account = "Mandiri"))
        it.undoByUser(first)
        assertEquals("coffee", book.details[only().id]!!.notes)
        assertEquals(1, payments.found.value.size)
    }

    @Test
    fun `a setting is changed, and taken back`() = test {
        assertEquals("shake is on now.", assertIs<Reply.Done>(it.change("Shake", " ON ")).message)
        assertEquals("on" to AppSetting.SHAKE, settings[AppSetting.SHAKE] to changed?.setting)
        assertIs<Reply.Done>(assistant().undo())
        assertEquals("off" to null, settings[AppSetting.SHAKE] to changed)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
    }

    @Test
    fun `what needs the user is opened and not changed`() = test {
        listOf("reminders" to Destination.REMINDERS, "main_currency" to Destination.CURRENCIES, "payments_from_notifications" to Destination.PAYMENT_NOTIFICATIONS, "drive_backup" to Destination.SETTINGS)
            .forEach { (setting, place) -> assertEquals(place, assertIs<Reply.Done>(it.change(setting, if (setting == "main_currency") "choose" else "on")).open, setting) }
        // A backup that is off has no period yet.
        assertEquals(Destination.SETTINGS, assertIs<Reply.Done>(it.change("folder_backup_every", "week")).open)
        assertEquals("off", settings[AppSetting.REMINDERS])
        assertNull(changed)
    }

    @Test
    fun `an impossible setting changes nothing`() = test {
        listOf("lock" to "off", "app_lock" to "off", "assistant" to "on", "shake" to "maybe", "decimals" to "0", "reminder_time" to "7").forEach { (setting, value) ->
            assertEquals(Reply.Why.INVALID, it.change(setting, value).why(), setting)
        }
        assertTrue("08:00, 09:00" in it.change("reminder_time", "7").message)
        assertNull(changed)
    }

    @Test
    fun `undo after a setting that stayed doesn't take back an older payment`() = test {
        it.add(expense)
        it.change("shake", "off")
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        it.add(expense)
        it.change("reminders", "on")
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertEquals(2, book.ledger.transactions.size)
        // And the other way round.
        it.change("shake", "on")
        it.add(expense)
        it.undo()
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertEquals(2 to "on", book.ledger.transactions.size to settings[AppSetting.SHAKE])
    }

    @Test
    fun `a setting the user changed since is theirs`() = test {
        it.change("reminder_time", "20:00")
        val change = changed!!
        settings[AppSetting.REMINDER_TIME] = "12:00"
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        it.undoByUser(change)
        assertEquals("12:00", settings[AppSetting.REMINDER_TIME])
        // The button of its own notification, after something else was changed.
        it.change("shake", "on")
        val shake = changed!!
        it.change("reminder_time", "08:00")
        it.undoByUser(shake)
        assertEquals("off" to "08:00", settings[AppSetting.SHAKE] to settings[AppSetting.REMINDER_TIME])
        assertIs<Reply.Done>(it.undo())
        assertEquals("12:00", settings[AppSetting.REMINDER_TIME])
    }

    @Test
    fun `while the app is locked, a payment can be added, but no setting changed`() = test {
        it.change("shake", "on")
        locked = true
        assertEquals(listOf(Reply.Why.LOCKED, Reply.Why.LOCKED), listOf(it.change("shake", "off").why(), it.undo().why()))
        assertEquals("on", settings[AppSetting.SHAKE])
        assertIs<Reply.Done>(it.add(expense))
        assertIs<Reply.Done>(it.undo())
        assertEquals(Destination.BILLS, assertIs<Reply.Done>(it.open("bills")).open)
    }

    private fun withFull(block: suspend (Assistant) -> Unit) = test {
        interfaces.load()
        interfaces.save(layouts.read(ReadyLayout.FULL), book)
        block(it)
    }

    @Test
    fun `the layout is changed in steps, and taken back one by one`() = withFull {
        val full = layout
        val reply = assertIs<Reply.Done>(it.showPart("budgets", "start", "top", null)).message
        assertEquals("all_budgets", start().first())
        assertTrue(listOf("home", "history", "tab", "all_budgets").none { secret -> secret in reply.lowercase() }, reply)
        val first = layout
        assertIs<Reply.Done>(it.hidePart("bills", null))
        assertTrue("next_bills" !in start() && layoutShown)
        // Also after Android has stopped the app.
        assertIs<Reply.Done>(assistant().undo())
        assertEquals(first, layout)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        // The button goes back to before the first step.
        it.showPart("loans", "start", null, "budgets")
        assertEquals(listOf("all_budgets", "loans"), start().take(2))
        it.undoLayoutByUser()
        assertEquals(full to false, layout to layoutShown)
        it.undoLayoutByUser()
        assertEquals(full, layout)
    }

    @Test
    fun `a layout the user changed since is theirs`() = withFull {
        it.hidePart("budgets", null)
        interfaces.save(layouts.read(ReadyLayout.BASIC), book)
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        it.undoLayoutByUser()
        assertEquals(layouts.read(ReadyLayout.BASIC), layout)
        // And a new step begins there.
        it.showPart("loans", null, null, null)
        it.undoLayoutByUser()
        assertEquals(layouts.read(ReadyLayout.BASIC), layout)
    }

    @Test
    fun `the button in the chat doesn't take back what the assistant did`() = withFull {
        interfaces.save(layouts.read(ReadyLayout.BASIC), book, undoable = true)
        it.showPart("loans", null, null, null)
        assertFalse(interfaces.undo())
        assertTrue("loans" in start())
    }

    @Test
    fun `a ready-made layout keeps the currencies, and speaks the language of the app`() = withFull {
        interfaces.setCurrencies(CurrencyMode.SEVERAL)
        assertIs<Reply.Done>(it.chooseLayout("Bills"))
        assertEquals(listOf("Tagihan", CurrencyMode.SEVERAL), listOf(layout.screen("home")!!.title, layout.currencies))
        // Again changes nothing, so there is nothing to take back.
        assertIs<Reply.Done>(it.chooseLayout("bills"))
        assertEquals(Reply.Why.NOT_FOUND, it.undo().why())
        assertIs<Reply.Done>(it.showPart("budgets", "budgets", null, null))
        assertEquals(listOf("home", "budgets"), layout.tabs.map { tab -> tab.screen })
    }

    @Test
    fun `what can't be done to a layout changes nothing`() = withFull {
        val full = layout
        val replies = listOf(
            it.showPart("lock", null, null, null), it.showPart("budgets", "settings", null, null), it.showPart("budgets", null, "left", null), it.showPart("budgets", null, null, "nothing"),
            it.showPart("bills", "bills", null, null), it.hidePart("budgets", "start"), it.hidePart("everything", null), it.chooseLayout("mine"),
        )
        assertEquals(List(5) { Reply.Why.INVALID } + Reply.Why.NOT_FOUND + Reply.Why.INVALID + Reply.Why.INVALID, replies.map { reply -> reply.why() })
        assertTrue(replies.all { reply -> "Nothing was changed." in reply.message })
        locked = true
        assertEquals(listOf(Reply.Why.LOCKED, Reply.Why.LOCKED), listOf(it.hidePart("bills", null).why(), it.chooseLayout("basic").why()))
        assertEquals(full to false, layout to layoutShown)
    }

    @Test
    fun `without a layout there is no part to move, but one can be chosen`() = test {
        assertEquals(Reply.Why.NOT_READY, it.showPart("budgets", null, null, null).why())
        assertIs<Reply.Done>(it.chooseLayout("full"))
        assertEquals(5, layout.tabs.size)
        // There is no earlier one to go back to.
        assertEquals(false to Reply.Why.NOT_FOUND, layoutShown to it.undo().why())
    }

    /** The lists are written twice, because an annotation can't read the others. */
    @Test
    fun `what an assistant reads is what the app has`() = test {
        val text = File("build/generated/ksp/debug/resources/assets/assistant_functions.xml").readText()
        val functions = Regex("<appfunction>.*?</appfunction>", RegexOption.DOT_MATCHES_ALL).findAll(text).map { function -> function.value }.toList()
        assertEquals(AndroidFunctionList.functions().toSet(), functions.map { function -> Regex("<id>(.*#.*)</id>").find(function)!!.groupValues[1] }.toSet())
        assertTrue(functions.all { function -> "<enabledByDefault>false</enabledByDefault>" in function })

        fun of(name: String) = functions.single { function -> "#$name</id>" in function }
        fun choices(name: String) = Regex("<enumValues>(.*?)</enumValues>").findAll(of(name)).map { choice -> choice.groupValues[1] }.toList()
        assertEquals(AppSetting.entries.map { setting -> setting.id }.sorted(), choices("changeSetting").sorted())
        assertEquals(Destination.entries.map { place -> place.id }.sorted(), choices("openScreen").sorted())
        val parts = LayoutPart.entries.map { part -> part.id }
        val screens = LayoutScreen.entries.map { screen -> screen.id }
        assertEquals(parts + screens + listOf("top", "bottom") + parts, choices("showPart"))
        assertEquals(parts + screens, choices("hidePart"))
        assertEquals(ReadyLayout.entries.map { layout -> layout.id }, choices("chooseLayout"))
        choices("openScreen").forEach { screen -> assertIs<Reply.Done>(it.open(screen)) }
        val described = Regex("<description>(.*?)</description>", RegexOption.DOT_MATCHES_ALL).findAll(of("changeSetting")).joinToString { it.groupValues[1] }
        val words = Regex("[\\w:]+").findAll(described).map { word -> word.value }.toSet()
        assertEquals(emptyList(), AppSetting.entries.flatMap { setting -> setting.values + setting.id } - words)
    }

    @Test
    fun `turned off while Android doesn't know the app yet, it stays off`() = test {
        offered.clear()
        knowsTheApp.value = false
        it.turn(true)
        it.turn(false)
        knowsTheApp.value = true
        assertEquals(listOf(false), offered)
    }

    @Test
    fun `Android is told again when the app starts, if it is on`() = test {
        it.start()
        it.turn(false)
        it.start()
        assertEquals(listOf(true, true, false), offered)
    }
}
