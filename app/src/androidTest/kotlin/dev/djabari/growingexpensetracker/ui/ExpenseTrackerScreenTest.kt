package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Insets
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.Destination
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.AiConnection
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.AiProvider
import dev.djabari.growingexpensetracker.ai.AiRequest
import dev.djabari.growingexpensetracker.ai.AiResult
import dev.djabari.growingexpensetracker.ai.AiService
import dev.djabari.growingexpensetracker.ai.AiSetup
import dev.djabari.growingexpensetracker.ai.ConnectedLineAssistant
import dev.djabari.growingexpensetracker.ai.InterfaceDesigner
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.nano.NanoAnswer
import dev.djabari.growingexpensetracker.nano.NanoModel
import dev.djabari.growingexpensetracker.nano.NanoStatus
import dev.djabari.growingexpensetracker.payments.InstalledApp
import dev.djabari.growingexpensetracker.payments.PaymentAccess
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.receipts.Originals
import dev.djabari.growingexpensetracker.receipts.Piece
import dev.djabari.growingexpensetracker.receipts.ReaderState
import dev.djabari.growingexpensetracker.receipts.ReceiptScanner
import dev.djabari.growingexpensetracker.receipts.TextReader
import dev.djabari.growingexpensetracker.reminders.BillNotifier
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.reminders.ReminderSettings
import dev.djabari.growingexpensetracker.settings.AppSettingsDesk
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.FormSpec
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.LayoutPart
import dev.djabari.growingexpensetracker.spec.LayoutScreen
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.spec.ScreenSpec
import dev.djabari.growingexpensetracker.spec.Step
import dev.djabari.growingexpensetracker.spec.TabIcon
import dev.djabari.growingexpensetracker.spec.TabSpec
import dev.djabari.growingexpensetracker.spec.layoutFor
import dev.djabari.growingexpensetracker.spec.showing
import dev.djabari.growingexpensetracker.transfer.Answer
import dev.djabari.growingexpensetracker.transfer.Archive
import dev.djabari.growingexpensetracker.transfer.AttachmentSource
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.BackupContent
import dev.djabari.growingexpensetracker.transfer.BackupFolder
import dev.djabari.growingexpensetracker.transfer.BackupProblem
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.Csv
import dev.djabari.growingexpensetracker.transfer.Drive
import dev.djabari.growingexpensetracker.transfer.DriveFile
import dev.djabari.growingexpensetracker.transfer.SqliteFile
import dev.djabari.growingexpensetracker.transfer.Written
import dev.djabari.growingexpensetracker.transfer.fetch
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.form.ReceiptTools
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Uses the app the way a person would. Runs on an emulator set to English, because Robolectric never
 * becomes idle while a dialog with a text field is open.
 */
class ExpenseTrackerScreenTest {
    @get:Rule
    val screen = createComposeRule(ComposeUiTestConfig(effectContext = ShortAnimations, testTimeout = 15.minutes))

    private val today = LocalDate.of(2027, 1, 3)
    private val database = Room
        .inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val store = LedgerStore(database)
    private val interfaces = InterfaceStore(database)
    /** Changing it starts the app again. */
    private val shown = mutableStateOf<String?>(null)
    private val book get() = store.book.value!!
    private val vault = FakeVault()
    private val documents = FakeDocuments()
    private val attachmentFolder = File(ApplicationProvider.getApplicationContext<Context>().filesDir, "test_attachments").apply { deleteRecursively() }
    private val attachments = AttachmentStore(attachmentFolder)
    private val picker = FakePicker()
    private val receiptReader = FakeTextReader()
    private val receipts = Originals(File(attachmentFolder, "originals")).let { ReceiptTools(ReceiptScanner(attachments, receiptReader, it), it) }
    private val backup = AutoBackup(
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_backup", Context.MODE_PRIVATE), NoFolder,
    )
    private val quickStore = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_quick", Context.MODE_PRIVATE).apply { edit(commit = true) { clear() } }
    private val quickEntry = QuickEntrySettings(quickStore)
    /** What the user says next. */
    private var spoken = ""
    private val drive = FakeDrive()
    private val cloud = CloudBackup(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_cloud", Context.MODE_PRIVATE), drive)
    private val cloudAccess = FakeCloudAccess(drive)
    private val payments = PaymentInbox(
        database, ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_payments", Context.MODE_PRIVATE),
    ) { book.currencies }
    private val access = FakeAccess()
    private var alarm: LocalDateTime? = null
    private val reminders = BillReminders(
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_reminders", Context.MODE_PRIVATE), { alarm = it },
        object : BillNotifier {
            override fun show(bills: List<Transaction>, book: Book, today: LocalDate) = Unit
            override fun keepOnly(unpaid: Set<Long>) = Unit
        },
    )
    private val reminderAccess = FakeReminderAccess()
    /** What the phone's vibration would have said. */
    private val felt = mutableListOf<HapticFeedbackType>()
    private val answers = ArrayDeque<AiResult>()
    private val provider = object : AiProvider {
        override suspend fun generate(request: AiRequest) = answers.removeFirst()
    }
    private val chatScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val nanoStore = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_nano", Context.MODE_PRIVATE).apply { edit(commit = true) { clear() } }
    private val nanoModel = FakeNano()
    private val nano by lazy { Nano(nanoStore, nanoModel, chatScope) }
    private val chat by lazy {
        AiChat(database, interfaces, InterfaceDesigner(provider, spec(ReadyLayout.BASIC)), { book }, chatScope, AppSettingsDesk(store, backup, cloud, nano, reminders, quickEntry))
    }

    @After
    fun close() {
        chatScope.cancel()
        database.close()
        runBlocking { backup.turnOff() }
        runBlocking { cloud.turnOff() }
        reminders.change(ReminderSettings(), null, LocalDateTime.now())
        payments.apps.value.forEach { payments.choose(it, false) }
        attachmentFolder.deleteRecursively()
    }

    private var activity: ComponentActivity? = null

    /** The budget of a widget that was tapped. */
    private val tappedBudget = mutableStateOf<Long?>(null)
    /** What an assistant or a reminder opens. */
    private val destination = mutableStateOf<Destination?>(null)

    /** Opens the app with [layout], after [prepare] has added data. */
    private fun start(layout: ReadyLayout? = ReadyLayout.FULL, prepare: suspend () -> Unit = {}) {
        runBlocking {
            store.load()
            interfaces.load()
            if (layout != null) {
                store.chooseCurrency("USD", 2)
                prepare()
                show(spec(layout))
            }
        }
        screen.setContent {
            activity = LocalActivity.current as ComponentActivity
            val book by store.book.collectAsState()
            val saved by interfaces.saved.collectAsState()
            val haptics = remember { object : HapticFeedback { override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { felt += hapticFeedbackType } } }
            CompositionLocalProvider(LocalHapticFeedback provides haptics, LocalSpeech provides Speech { onHeard -> { onHeard(spoken) } }) {
                ExpenseTrackerTheme { key(shown.value) { ExpenseTracker(book!!, store, saved!!, interfaces, chat, ConnectedLineAssistant(provider), nano, vault, backup, cloud, payments, reminders, quickEntry, attachments, today, showing = destination.value, onShown = { destination.value = null }, showingBudget = tappedBudget.value, onBudgetShown = { tappedBudget.value = null }, documents = documents, access = access, reminderAccess = reminderAccess, cloudAccess = cloudAccess, attachmentPicker = picker, receipts = receipts) } }
            }
        }
    }

    private fun spec(layout: ReadyLayout): InterfaceSpec {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        return InterfaceSpec.parse(assets.open(layout.file).bufferedReader().readText())
    }

    private suspend fun show(spec: InterfaceSpec) = assertEquals(emptyList<String>(), interfaces.save(spec, book))

    private fun SaveResult.id() = (this as SaveResult.Saved).id

    private fun waitFor(text: String, substring: Boolean = false) = try {
        screen.waitUntil(30_000) { screen.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }
    } catch (late: ComposeTimeoutException) {
        throw AssertionError("\"$text\" didn't appear. On the screen: ${textsShown()}", late)
    }

    /** All texts there are, also in fields, to see from a failed test where it stopped. */
    private fun textsShown(): List<String> = screen.onAllNodes(SemanticsMatcher("anything") { true }).fetchSemanticsNodes().flatMap {
        it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } +
            listOfNotNull(it.config.getOrNull(SemanticsProperties.EditableText)?.text?.let { text -> "[$text]" })
    }

    /** Taps something on a screen made of components, scrolling to it first. */
    private fun open(text: String) {
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text) and hasClickAction())
        screen.onNode(hasText(text) and hasClickAction()).performClick()
    }

    /** For what would otherwise end up under the tabs: scrolls [past] it and back. */
    private fun openFromAbove(text: String, past: String) {
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(past))
        open(text)
    }

    private fun type(field: String, text: String) =
        screen.onNode(hasSetTextAction() and hasText(field)).performScrollTo().performTextInput(text)

    private fun choose(field: String, option: String) {
        screen.onNodeWithText(field).performScrollTo().performClick()
        screen.onAllNodesWithText(option).onLast().performScrollTo().performClick()
    }

    /** Presses keys of the app's own keypad. */
    private fun press(keys: String) = keys.forEach { key ->
        val name = mapOf('.' to "Decimal point", '+' to "Plus", '×' to "Times")[key]
        if (name != null) screen.onNodeWithContentDescription(name).performClick()
        else screen.onNode(hasText("$key") and hasClickAction()).performClick()
    }

    /** Types an amount in a form, on the keypad that opens for it. */
    private fun amount(field: String, keys: String) {
        screen.onNode(hasText(field) and hasClickAction()).performScrollTo().performClick()
        waitFor("Done")
        press(keys)
        screen.onNodeWithText("Done").performClick()
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Done").fetchSemanticsNodes().isEmpty() }
    }

    /** Scrolling the form puts the keypad away, which covers the lower fields. */
    private fun hideKeypad() {
        scrollForm()
        screen.waitUntil(30_000) { screen.onAllNodes(hasContentDescription("Plus")).fetchSemanticsNodes().isEmpty() }
    }

    private fun scrollForm() =
        screen.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performTouchInput { swipeUp() }

    /** Chooses [name], or its [last] one where a transfer has it twice. */
    private fun chip(name: String, last: Boolean = false) {
        if (screen.onAllNodes(hasContentDescription("Plus")).fetchSemanticsNodes().isNotEmpty()) hideKeypad()
        val named = hasText(name) and isSelectable()
        val chip = (if (last) screen.onAllNodes(named).onLast() else screen.onNode(named)).performScrollTo()
        // That only scrolled the row it is in. The form may have it half under the amount.
        val form = screen.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val hidden = form.fetchSemanticsNode().positionInRoot.y - chip.fetchSemanticsNode().positionInRoot.y
        if (hidden > 0) form.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -hidden) }
        chip.performClick()
        chip.assertIsSelected()
    }

    /** Creates an item in a transaction form, which is then chosen. */
    private fun addNewChip(chip: String, name: String) {
        screen.onNodeWithText(chip).performScrollTo().performClick()
        screen.onNode(hasSetTextAction() and hasText("Name")).performTextInput(name)
        screen.onNodeWithText("Add").performClick()
        waitFor(name)
    }

    private fun save() = screen.onNodeWithText("Save").performClick()

    @Test
    fun currencyThenLayoutThenTheInterface() {
        start(layout = null)
        screen.onNodeWithText("Get started").performClick()
        screen.onNode(hasSetTextAction()).performTextInput("yen")
        waitFor("Japanese Yen")
        screen.onNodeWithText("Japanese Yen").performClick()
        waitFor("What do you want to use this app for?")
        // Describing it needs an AI, and without one there is a way back.
        screen.onNodeWithText("Describe it to the AI instead").performClick()
        waitFor("Connect the AI")
        screen.onNodeWithText("Continue without AI").performScrollTo().performClick()
        waitFor("Show my app")
        screen.onNode(isToggleable() and hasText("Income and expenses")).assertIsOn().performClick()
        screen.onNodeWithText("Show my app").assertIsNotEnabled()
        screen.onNode(isToggleable() and hasText("Income and expenses")).performClick()
        screen.onNode(isToggleable() and hasText("Budgets")).performScrollTo().performClick()
        screen.onNode(isToggleable() and hasText("Lent and borrowed")).performScrollTo().performClick()
        screen.onNodeWithText("Show my app").performClick()
        waitFor("This month")
        // Exactly what was picked.
        listOf("Home", "History", "Budgets", "Lent and borrowed").forEach { tab(it).assertExists() }
        tab("Charts").assertDoesNotExist()
        assertEquals(layoutFor(setOf(Feature.HISTORY, Feature.BUDGETS, Feature.LOANS), read = ::spec), interfaces.saved.value!!.spec)
    }

    /** Without the AI, the layout can still grow and shrink. */
    @Test
    fun theChoiceCanBeChangedLater() {
        start(ReadyLayout.BASIC) { store.addSource("Bank", 100) }
        screen.onNodeWithContentDescription("Assistant").performClick()
        screen.onNodeWithContentDescription("Ready-made layouts").performClick()
        waitFor("Pick what you need")
        screen.onNodeWithText("Pick what you need").performClick()
        waitFor("This replaces your current layout", substring = true)
        screen.onNode(isToggleable() and hasText("Income and expenses")).assertIsOn()
        screen.onNode(isToggleable() and hasText("Accounts")).performScrollTo().assertIsOff()
        screen.onNode(isToggleable() and hasText("Charts")).performScrollTo().performClick()
        // Looking doesn't change anything.
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Choose a layout")
        assertEquals(spec(ReadyLayout.BASIC), interfaces.saved.value!!.spec)
        screen.onNodeWithText("Pick what you need").performClick()
        waitFor("Use this layout")
        screen.onNode(isToggleable() and hasText("Charts")).performScrollTo().performClick()
        screen.onNodeWithText("Use this layout").performClick()
        waitFor("This month")
        tab("Charts").assertExists()
        tab("Budgets").assertDoesNotExist()
        assertEquals(listOf("Bank"), book.sourceNames.values.toList())
    }

    @Test
    fun withAKeyTheChoiceIsTheFirstRequest() {
        vault.hasKey.value = true
        start(layout = null)
        runBlocking { store.chooseCurrency("USD", 2) }
        waitFor("Show my app")
        screen.onNode(isToggleable() and hasText("Budgets")).performScrollTo().performClick()
        answer("Here is your app.", spec(ReadyLayout.BUDGETS))
        screen.onNodeWithText("Show my app").performClick()
        // It opens by itself.
        waitFor("This month")
        assertEquals(spec(ReadyLayout.BUDGETS), interfaces.saved.value!!.spec)
        assertEquals("I want to use this app for: Income and expenses, Budgets", chat.state.value.messages.first().text)
    }

    /** What the layout hides is found from the chat, with a key and without. */
    @Test
    fun theChatListsEverythingAndOpensIt() {
        start(ReadyLayout.BASIC) {
            val bank = store.addSource("Bank", 100_000).id()
            store.addTransaction(Transaction(0, 900, Direction.EXPENSE, bank, today, Kind.UPCOMING, dueDate = today, paid = false))
            store.addTransaction(Transaction(0, 5_000, Direction.EXPENSE, bank, today, Kind.LENT), Details(person = "Sam"))
        }
        screen.onNodeWithContentDescription("Assistant").performClick()
        waitFor("1 open · Not in your layout")
        screen.onNodeWithText("On your Home screen").assertExists()
        // Nobody could answer that.
        screen.onNodeWithText("Show").assertDoesNotExist()
        screen.onNodeWithText("Lent and borrowed").performScrollTo().performClick()
        waitFor("Record a repayment")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Spent this month")

        // Bills are in the history, wherever that is.
        screen.onNodeWithContentDescription("Assistant").performClick()
        waitFor("1 unpaid · Not in your layout")
        screen.onNodeWithText("Bills and subscriptions").performScrollTo().performClick()
        waitFor("Search notes, names and amounts")
        screen.onNode(hasText("Unpaid") and isSelectable()).assertIsSelected()

        // With a key, the AI can put it in the layout.
        vault.hasKey.value = true
        openSettings()
        waitFor("Everything in the app, and where to find it")
        screen.onNodeWithText("What can this app do?").performClick()
        waitFor("This is everything.", substring = true)
        answer("Here it is.", spec(ReadyLayout.FULL).let { full -> spec(ReadyLayout.BASIC).let { basic ->
            basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = it.components + full.screen("accounts")!!.components.last()) else it })
        } })
        screen.onAllNodesWithText("Show")[3].performScrollTo().performClick()
        waitFor("Add this to my layout: Lent and borrowed")
        waitFor("Here it is.")
        // The same list, one message up, knows it by now.
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("1 open · On your Home screen"))
    }

    @Test
    fun firstExpenseWithNewSourceAndCategory() {
        start(ReadyLayout.BASIC)
        open("Add expense")
        save()
        screen.onNodeWithText("Enter an amount above zero", substring = true).assertIsDisplayed()
        screen.onNodeWithText("Choose a source").assertIsDisplayed()
        // Nothing was saved, so it must not feel like it.
        assertEquals(listOf(HapticFeedbackType.Reject), felt)

        press("12.50")
        addNewChip("New category", "Food")
        addNewChip("New source", "Bank")
        assertFalse(HapticFeedbackType.Confirm in felt)
        save()

        waitFor("Spent this month")
        assertEquals(HapticFeedbackType.Confirm, felt.last())
        screen.onNodeWithText("$12.50").assertIsDisplayed()
        // The source with its balance, and the transaction.
        screen.onAllNodes(hasText("Bank", substring = true) and hasText("−$12.50")).assertCountEquals(2)
        assertEquals("Food", book.categoryNames[book.ledger.transactions.single().categoryId])
    }

    /** The phone's own back button. */
    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        screen.waitForIdle()
    }

    private fun tab(name: String) = screen.onNode(hasContentDescription(name) and isSelectable())

    /** A part of something leads to the tab that shows all of it. */
    /** Opened somewhere, then looked at something else. */
    @Test
    fun eachTabRemembersWhatIsOpenInIt() {
        start {
            val bank = store.addSource("Bank", 10_000).id()
            val cash = store.addSource("Cash", 500).id()
            repeat(30) { store.addTransaction(Transaction(0, 100L + it, Direction.EXPENSE, if (it % 2 == 0) bank else cash, today.minusDays(it.toLong())), Details("Lunch $it")) }
        }
        tab("Accounts").performClick()
        open("Cash")
        waitFor("Balance over time")
        tab("Charts").performClick()
        waitFor("Net worth over time")
        tab("Accounts").performClick()
        waitFor("Balance over time")
        waitFor("Cash")
        screen.onNodeWithContentDescription("Back").assertIsDisplayed()
        // Back from another tab leads to the first one, and what is open here stays.
        tab("Charts").performClick()
        waitFor("Net worth over time")
        pressBack()
        waitFor("Next bills")
        tab("Home").assertIsSelected()
        tab("Accounts").performClick()
        waitFor("Balance over time")
        // Tapped again, a tab starts from its beginning.
        tab("Accounts").performClick()
        waitFor("Lent and borrowed")
        screen.onNodeWithContentDescription("Back").assertDoesNotExist()

        // What was deleted in the meantime isn't opened again.
        open("Cash")
        waitFor("Balance over time")
        tab("Home").performClick()
        runBlocking { store.mergeSource(book.sourceNames.entries.single { it.value == "Cash" }.key, book.sourceNames.entries.single { it.value == "Bank" }.key) }
        tab("Accounts").performClick()
        waitFor("Lent and borrowed")

        // At its beginning, the list goes back to the top.
        tab("History").performClick()
        waitFor("Search notes, names and amounts")
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Lunch 29", substring = true))
        screen.onNodeWithText("Search notes, names and amounts").assertDoesNotExist()
        tab("History").performClick()
        waitFor("Search notes, names and amounts")
    }

    /** As Android 14 and newer report the finger. */
    @Test
    fun swipingBackShowsWhereItLeads() {
        start { store.addSource("Bank", 10_000) }
        val back = activity!!.onBackPressedDispatcher
        fun swipe(vararg progress: Float) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
            back.dispatchOnBackStarted(BackEventCompat(0f, 500f, 0f, BackEventCompat.EDGE_LEFT))
            progress.forEach { back.dispatchOnBackProgressed(BackEventCompat(it * 500, 500f, it, BackEventCompat.EDGE_LEFT)) }
        }
        fun lift(goes: Boolean) = InstrumentationRegistry.getInstrumentation().runOnMainSync { if (goes) back.onBackPressed() else back.dispatchOnBackCancelled() }
        tab("Accounts").performClick()
        open("Bank")
        waitFor("Balance over time")
        screen.onNodeWithText("Lent and borrowed").assertDoesNotExist()
        swipe(0.1f, 0.4f)
        // Both are there, and nothing is decided.
        waitFor("Lent and borrowed")
        screen.onNodeWithText("Balance over time").assertExists()
        lift(goes = false)
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Lent and borrowed").fetchSemanticsNodes().isEmpty() }
        screen.onNodeWithText("Balance over time").assertIsDisplayed()
        swipe(0.2f, 0.7f)
        lift(goes = true)
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Balance over time").fetchSemanticsNodes().isEmpty() }
        waitFor("Lent and borrowed")
        screen.onNodeWithContentDescription("Back").assertDoesNotExist()

        // The same over the whole interface.
        openSettings()
        waitFor("Your data")
        screen.waitForIdle()
        swipe(0.5f)
        waitFor("With an AI, you can change", substring = true)
        lift(goes = false)
        waitFor("Your data")
        screen.waitUntil(30_000) { screen.onAllNodesWithText("With an AI, you can change", substring = true).fetchSemanticsNodes().isEmpty() }
        pressBack()
        waitFor("With an AI, you can change", substring = true)
        pressBack()
        waitFor("Lent and borrowed")
        tab("Accounts").assertIsSelected()
    }

    @Test
    fun aPartLeadsToTheTabThatShowsAllOfIt() {
        start {
            val bank = store.addSource("Bank", 10_000).id()
            val food = store.addCategory("Food").id()
            repeat(7) { store.addTransaction(Transaction(0, 100L + it, Direction.EXPENSE, bank, today.minusDays(it.toLong()), categoryId = food), Details("Lunch $it")) }
        }
        screen.onNode(hasText("Net worth") and hasClickAction()).performClick()
        waitFor("Net worth over time")
        tab("Charts").assertIsSelected()
        // Nothing is recorded on charts.
        screen.onNodeWithContentDescription("Add transaction").assertDoesNotExist()
        pressBack()
        tab("Home").assertIsSelected()
        openFromAbove("History", past = "−$1.04")
        waitFor("Search notes, names and amounts")
        tab("History").assertIsSelected()
        screen.onNodeWithContentDescription("Add transaction").assertIsDisplayed()

        // The search is in the frame, and there is only one.
        tab("Accounts").performClick()
        waitFor("Lent and borrowed")
        screen.onNodeWithContentDescription("Add transaction").assertDoesNotExist()
        screen.onNodeWithContentDescription("Search").performClick()
        tab("History").assertIsSelected()
        screen.onNode(hasSetTextAction()).performTextInput("lunch 6")
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Lunch", substring = true).fetchSemanticsNodes().size == 1 }
        screen.onNode(hasText("−$1.06") and hasClickAction()).assertIsDisplayed()
    }

    /** A bill is a transaction, so it is found and paid where the others are. */
    @Test
    fun billsAreInTheHistoryAndLoansAreRepaidWhereTheyAre() {
        start {
            val bank = store.addSource("Bank", 100_000).id()
            repeat(4) { store.addTransaction(Transaction(0, 1_000L + it, Direction.EXPENSE, bank, today, Kind.UPCOMING, dueDate = today.plusDays(it.toLong()), paid = false)) }
            store.addTransaction(Transaction(0, 777, Direction.EXPENSE, bank, today))
            store.addTransaction(Transaction(0, 5_000, Direction.EXPENSE, bank, today, Kind.LENT), Details(person = "Sam"))
        }
        // The next three, and the way to all of them.
        openFromAbove("See all", past = "Recent")
        waitFor("Search notes, names and amounts")
        screen.onNode(hasText("Unpaid") and isSelectable()).assertIsSelected()
        screen.onNodeWithText("−$7.77").assertDoesNotExist()
        screen.onAllNodes(hasContentDescription("Mark paid")).onFirst().performClick()
        screen.waitUntil(30_000) { book.ledger.transactions.count { !it.paid } == 3 }
        assertEquals(true, book.ledger.transactions.first().paid)
        // Among everything else, they are one row that opens.
        screen.onNode(hasText("Unpaid") and isSelectable()).performClick()
        waitFor("−$7.77")
        screen.onNodeWithText("Due Jan 5, 2027", substring = true).assertDoesNotExist()
        screen.onNodeWithText("Upcoming").performClick()
        waitFor("Due Jan 5, 2027", substring = true)
        screen.onNodeWithText("Upcoming").performClick()
        // What is looked for is shown at once.
        screen.onNode(hasSetTextAction()).performTextInput("10.02")
        waitFor("Due Jan 5, 2027", substring = true)
        screen.onNodeWithText("Nothing matches").assertDoesNotExist()
        screen.onNodeWithContentDescription("Clear").performClick()

        tab("Accounts").performClick()
        waitFor("Record a repayment")
        screen.onNodeWithText("Record a repayment").performClick()
        waitFor("Loan being repaid")
        // It says what it is for, so it can't become something else.
        screen.onNodeWithText("Transfer").assertDoesNotExist()
        screen.onNodeWithText("Upcoming bill").assertDoesNotExist()
        save()
        waitFor("No open loans")
        assertEquals(0, book.ledger.outstanding(book.ledger.transactions.first { it.kind == Kind.LENT }.id))
    }

    /** The same taps in a layout without those tabs. */
    @Test
    fun whatTheLayoutHidesStillHasAScreen() {
        start(ReadyLayout.BASIC) {
            val bank = store.addSource("Bank", 10_000).id()
            val cash = store.addSource("Cash").id()
            repeat(12) { store.addTransaction(Transaction(0, 100L + it, Direction.EXPENSE, if (it == 0) cash else bank, today.minusDays(it.toLong())), Details("Lunch $it")) }
        }
        runBlocking {
            val basic = spec(ReadyLayout.BASIC)
            show(basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = listOf(ComponentSpec("worth", ComponentType.NET_WORTH_CARD)) + it.components) else it }))
        }
        waitFor("Net worth")
        open("Charts")
        waitFor("Net worth over time")
        screen.onNodeWithContentDescription("Add transaction").assertDoesNotExist()
        pressBack()
        waitFor("Spent this month")
        screen.onNodeWithContentDescription("Search").performClick()
        waitFor("Search notes, names and amounts")
        screen.onNode(hasSetTextAction()).performTextInput("nothing like this")
        waitFor("Nothing matches")
        screen.onNodeWithContentDescription("Clear").performClick()
        screen.onNode(hasSetTextAction()).performTextInput("cash")
        waitFor("Lunch 0", substring = true)
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Spent this month")

        // Added from a source, it is about that source.
        open("Bank")
        waitFor("Balance · 11 transactions")
        screen.onNodeWithContentDescription("Add transaction").performClick()
        press("5")
        save()
        waitFor("Balance · 12 transactions")
        assertEquals("Bank", book.sourceNames[book.ledger.transactions.last().sourceId])
    }

    @Test
    fun aShortFormCanShowTheRest() {
        start(ReadyLayout.BASIC) { store.addSource("Bank") }
        open("Add expense")
        press("20")
        screen.onNodeWithText("Yesterday").assertDoesNotExist()
        screen.onNodeWithText("Show all fields").performScrollTo().performClick()
        chip("Yesterday")
        // It says that it adds an expense, so it can't add anything else.
        screen.onNodeWithText("Income").assertDoesNotExist()
        save()
        waitFor("Spent this month")
        assertEquals(today.minusDays(1), book.ledger.transactions.single().date)
        // The complete form edits it, with nothing left to show.
        open("Uncategorized")
        waitFor("Edit transaction")
        screen.onNodeWithText("Show all fields").assertDoesNotExist()
        screen.onNodeWithText("Income").assertExists()
        chip("Today")
        save()
        waitFor("Spent this month")
        assertEquals(today, book.ledger.transactions.single().date)
        assertEquals(2_000, book.ledger.transactions.single().amount)
    }

    @Test
    fun theAddButtonCalculatesAndRemembers() {
        start {
            store.addSource("Bank")
            val cash = store.addSource("Cash").id()
            val food = store.addCategory("Food").id()
            val life = store.addBudgetPost("Life", BudgetPost(0, 10_000, today, rule = CategoryRule.Chosen)).id()
            store.addTransaction(Transaction(0, 100, Direction.EXPENSE, cash, today, categoryId = food, budgetPostId = life))
        }
        // Home has a button of its own in view, so the app's add button waits.
        screen.onNodeWithContentDescription("Add transaction").assertDoesNotExist()
        screen.onNode(hasContentDescription("History") and isSelectable()).performClick()
        screen.onNodeWithContentDescription("Add transaction").performClick()
        press("12.50+3×2")
        screen.onNodeWithText("= $18.50").assertIsDisplayed()
        chip("Food")
        chip("Life")
        save()
        waitFor("−$18.50")
        val added = book.ledger.transactions.last()
        assertEquals("Cash", book.sourceNames[added.sourceId])
        assertEquals("Life", book.budgetPostNames[added.budgetPostId])
        assertEquals(1850, added.amount)
    }

    @Test
    fun tabsCanBeTappedHeldAndSlidAlong() {
        start()
        tab("Home").assertIsSelected()
        // From the first to the last one, without lifting the finger.
        tab("Home").performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(width / 4f, 0f)) }
            up()
        }
        tab("Charts").assertIsSelected()
        screen.onNodeWithText("Net worth over time").assertExists()
        // The name only shows while a tab is held.
        screen.onNodeWithText("Accounts").assertDoesNotExist()
        tab("Accounts").performTouchInput { longClick() }
        screen.onNodeWithText("Accounts").assertExists()
        tab("Accounts").performClick()
        waitFor("Lent and borrowed")
        tab("Accounts").assertIsSelected()
    }

    @Test
    fun loanIsRepaidButNotBeyondItsAmount() {
        start {
            val bank = store.addSource("Bank").id()
            store.addTransaction(Transaction(0, 5_000, Direction.EXPENSE, bank, today, Kind.LENT), Details(person = "Sam"))
        }
        open("Add transaction")
        press("60")
        chip("Repayment")
        chip("Lent: Sam")
        save()
        waitFor("Repayments can't add up to more than the loan")
        assertEquals(1, book.ledger.transactions.size)

        // The keypad made room for the rest of the form.
        screen.onNode(hasText("$60")).performClick()
        repeat(2) { screen.onNodeWithContentDescription("Delete the last digit").performClick() }
        press("50")
        save()
        waitFor("Net worth")
        assertEquals(Direction.INCOME, book.ledger.transactions.last().direction)
        assertEquals(0, book.ledger.outstanding(book.ledger.transactions.first().id))
    }

    @Test
    fun payingASubscriptionShowsTheNextBill() {
        start { store.addSource("Bank") }
        open("Add transaction")
        press("12.99")
        chip("Subscription")
        // When it is due and how often it repeats appeared further down.
        scrollForm()
        screen.onNodeWithText("Every month").assertIsDisplayed()
        save()
        waitFor("Net worth")
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Recent"))
        waitFor("Due Jan 3, 2027 · Every month")
        screen.onNodeWithText("Mark paid").performClick()
        waitFor("Due Feb 3, 2027 · Every month")
    }

    @Test
    fun aBillAndARepeatAreSkipped() {
        start {
            val bank = store.addSource("Bank").id()
            store.addTransaction(
                Transaction(0, 1_299, Direction.EXPENSE, bank, today, Kind.SUBSCRIPTION, dueDate = today, paid = false),
                Details(notes = "Films", repeat = Repeat.startingOn(today, RepeatEvery.MONTH)),
            )
            store.addTransaction(
                Transaction(0, 900, Direction.INCOME, bank, today, Kind.REPEATING),
                Details(repeat = Repeat.startingOn(today, RepeatEvery.MONTH)),
            )
        }
        // In the list of bills. Cancelling keeps it.
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Recent"))
        waitFor("Due Jan 3, 2027 · Every month · Films")
        screen.onNodeWithText("Skip").performClick()
        screen.onNodeWithText("Jan 3, 2027 stays in the history as skipped", substring = true).assertIsDisplayed()
        screen.onNodeWithText("Cancel").performClick()
        screen.onNodeWithText("Skip").performClick()
        screen.onNode(hasText("Skip") and hasAnyAncestor(isDialog())).performClick()
        waitFor("Due Feb 3, 2027 · Every month · Films")

        // In its form, which closes.
        screen.onNodeWithText("Due Feb 3, 2027 · Every month · Films").performClick()
        waitFor("Edit transaction")
        screen.onNodeWithText("Skip Feb 3, 2027").performScrollTo().performClick()
        screen.onNode(hasText("Skip") and hasAnyAncestor(isDialog())).performClick()
        waitFor("Due Mar 3, 2027 · Every month · Films")
        assertEquals(listOf("2027-03-03"), book.openBills.map { "${it.dueDate}" })

        // Above the history, where someone looks for it who has no list of bills.
        screen.onNode(hasContentDescription("History") and isSelectable()).performClick()
        screen.onNodeWithText("Upcoming").performClick()
        screen.onNodeWithText("Skip").performClick()
        screen.onNode(hasText("Skip") and hasAnyAncestor(isDialog())).performClick()
        waitFor("Due Apr 3, 2027 · Bank · Films")
        screen.onNodeWithText("Upcoming").performClick()

        // A repeating one stays open and says what is next.
        screen.onAllNodes(hasText("+$9.00") and hasClickAction()).onFirst().performClick()
        waitFor("Edit transaction")
        screen.onNodeWithText("Skip Feb 3, 2027").performScrollTo().performClick()
        screen.onNode(hasText("Skip") and hasAnyAncestor(isDialog())).performClick()
        waitFor("Skip Mar 3, 2027")
        assertEquals(1, book.ledger.transactions.count { it.kind == Kind.REPEATING })

        // All four are in the history, and one of them is paid after all.
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Skipped · Bank")
        screen.onAllNodes(hasText("Skipped", substring = true)).assertCountEquals(4)
        screen.onAllNodesWithText("Skipped · Bank · Films").onFirst().performClick()
        waitFor("This was skipped, so it counts in no total.")
        screen.onNodeWithText("Pay it after all").performScrollTo().performClick()
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Pay it after all").fetchSemanticsNodes().isEmpty() }
        assertEquals(2, book.openBills.size)
        screen.onNodeWithText("open the newest transaction", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun deletingACategoryMovesItsTransactions() {
        start(ReadyLayout.BUDGETS) {
            val bank = store.addSource("Bank").id()
            val food = store.addCategory("Food").id()
            repeat(2) { store.addTransaction(Transaction(0, 100, Direction.EXPENSE, bank, today, categoryId = food)) }
        }
        tab("Accounts").performClick()
        waitFor("Categories")
        open("Food")
        // Its transactions first, with what they add up to.
        waitFor("2 transactions")
        screen.onNodeWithContentDescription("Edit category").performClick()
        screen.onNodeWithContentDescription("Delete").performClick()
        screen.onNodeWithText("2 transactions will become Uncategorized", substring = true).assertIsDisplayed()
        screen.onNodeWithText("Delete").performClick()
        waitFor("Categories")
        assertEquals(listOf(null, null), book.ledger.transactions.map { it.categoryId })
    }

    @Test
    fun deletingTheNewestRepeatCanKeepTheSeries() {
        start {
            val bank = store.addSource("Bank").id()
            val start = today.minusDays(7)
            store.addTransaction(
                Transaction(0, 900, Direction.INCOME, bank, start, Kind.REPEATING),
                Details(repeat = Repeat.startingOn(start, RepeatEvery.WEEK)),
            )
            store.addDueRepeats(today)
        }
        screen.onNode(hasContentDescription("History") and isSelectable()).performClick()
        screen.onAllNodes(hasText("+$9.00") and hasClickAction()).onFirst().performClick()
        waitFor("Edit transaction")
        screen.onNodeWithContentDescription("Delete").performClick()
        screen.onNodeWithText("Delete, keep repeating").performClick()
        screen.waitUntil(30_000) {
            screen.onAllNodesWithText("Edit transaction").fetchSemanticsNodes().isEmpty()
        }
        val left = book.ledger.transactions.single()
        assertEquals(today.plusDays(7), book.details.getValue(left.id).repeat!!.next)
    }

    @Test
    fun aTotalOpensWhatItIsMadeOf() {
        start {
            val bank = store.addSource("Bank", 10_000).id()
            val food = store.addCategory("Food").id()
            store.addTransaction(Transaction(0, 1_050, Direction.EXPENSE, bank, today, categoryId = food))
            store.addTransaction(Transaction(0, 725, Direction.EXPENSE, bank, today, categoryId = food))
            store.addTransaction(Transaction(0, 300, Direction.EXPENSE, bank, today))
            // Neither is spending of this month.
            store.addTransaction(Transaction(0, 9_900, Direction.EXPENSE, bank, today.minusMonths(2), categoryId = food))
            store.addTransaction(Transaction(0, 4_400, Direction.EXPENSE, bank, today, Kind.LENT), Details(person = "Sam"))
        }
        screen.onNode(hasContentDescription("Charts") and isSelectable()).performClick()
        waitFor("Net worth over time")
        // Its row in the chart, not the category in the list below.
        openFromAbove("86%", past = "Categories")
        waitFor("2 transactions")
        screen.onNodeWithText("$17.75").assertIsDisplayed()
        // The day adds up to the same.
        screen.onNode(hasText("Today") and hasText("−$17.75")).assertIsDisplayed()
        // The filters can be changed from there.
        screen.onNodeWithText("This month").performClick()
        screen.onNodeWithText("All time").performClick()
        waitFor("3 transactions")
        screen.onNodeWithText("$116.75").assertIsDisplayed()
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("By category")
        openFromAbove("Uncategorized", past = "Categories")
        waitFor("1 transaction")

        tab("Accounts").performClick()
        waitFor("Lent and borrowed")
        open("Bank")
        waitFor("Balance · 5 transactions")
        tab("Home").performClick()
        waitFor("Next bills")
        open("Expenses")
        waitFor("3 transactions")
        screen.onNodeWithText("$20.75").assertIsDisplayed()
    }

    /** Every card about a period can show another one, from the same list. */
    @Test
    fun aCardCanShowAnotherPeriod() {
        start(ReadyLayout.BASIC) {
            val bank = store.addSource("Bank", 100_000).id()
            store.addTransaction(Transaction(0, 1_000, Direction.EXPENSE, bank, today))
            store.addTransaction(Transaction(0, 2_000, Direction.EXPENSE, bank, today.minusMonths(1)))
            store.addTransaction(Transaction(0, 4_000, Direction.EXPENSE, bank, today.minusYears(2)))
        }
        waitFor("$10.00")
        screen.onNodeWithContentDescription("Period: This month").performClick()
        screen.onNodeWithText("Last month").performClick()
        waitFor("$20.00")
        // "Spent this month" would be wrong now.
        screen.onNodeWithText("Spent this month").assertDoesNotExist()
        screen.onNodeWithContentDescription("Period: Last month").performClick()
        screen.onNodeWithText("All time").performClick()
        waitFor("$70.00")
        // What it leads to is about the same time.
        screen.onNode(hasText("Expenses") and hasClickAction()).performClick()
        waitFor("3 transactions")
        screen.onNodeWithText("Date").performClick()
        screen.onNodeWithText("Own dates…").performClick()
        waitFor("From the first to the last day")
        screen.onNodeWithText("OK").assertIsNotEnabled()
        screen.onNodeWithText("Cancel").performClick()
        screen.onNodeWithContentDescription("Back").performClick()
        // It stays as it was left.
        waitFor("$70.00")
    }

    /**
     * The phone's keyboard may still be there when the sheet opens, and leaves in its own time. A key that moves with it is
     * missed, by a quick user as well.
     */
    @Test
    fun theKeysOfAnAmountStayWhereTheyAreWhileTheKeyboardLeaves() {
        assumeTrue(Build.VERSION.SDK_INT >= 30)
        start(ReadyLayout.BUDGETS)
        screen.onAllNodesWithText("Add").onFirst().performClick()
        screen.onNode(hasText("Spending limit") and hasClickAction()).performScrollTo().performClick()
        waitFor("Done")
        fun keys() = listOf("5", "Done").map { screen.onNode(hasText(it) and hasClickAction()).fetchSemanticsNode().boundsInWindow }
        val before = keys()
        // The sheet is the window that opened last.
        fun keyboard(height: Int) {
            screen.runOnUiThread {
                val sheet = WindowInspector.getGlobalWindowViews().last()
                val now = WindowInsets.Builder(sheet.rootWindowInsets).setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height))
                sheet.dispatchApplyWindowInsets(now.setVisible(WindowInsets.Type.ime(), height > 0).build())
            }
            screen.waitForIdle()
        }
        keyboard(600)
        assertEquals(before, keys())
        keyboard(0)
        assertEquals(before, keys())
    }

    @Test
    fun aBudgetWithItsOwnDatesCountsWhatIsAlreadyThere() {
        start(ReadyLayout.BUDGETS) {
            val bank = store.addSource("Bank").id()
            store.addTransaction(Transaction(0, 2_500, Direction.EXPENSE, bank, today))
            store.addTransaction(Transaction(0, 900, Direction.EXPENSE, bank, today.minusDays(1)))
        }
        runBlocking { store.addBudgetPost("Trip", BudgetPost(0, 10_000, today, today.plusDays(4), BudgetCycle.ONCE)) }
        waitFor("$75.00 left")
        open("Trip")
        waitFor("Spending")
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Today") and hasText("−$25.00"))
        screen.onNodeWithText("−$9.00").assertDoesNotExist()
        screen.onNodeWithContentDescription("Back").performClick()

        // Such a budget can't be saved without an end.
        waitFor("$75.00 left")
        screen.onAllNodesWithText("Add").onFirst().performClick()
        type("Name", "Month")
        amount("Spending limit", "50")
        screen.onNodeWithText("Own dates").performScrollTo().performClick()
        save()
        waitFor("Choose when the budget ends")
        screen.onNodeWithText("Monthly").performScrollTo().performClick()
        save()
        // It starts with the month, so both expenses are in it.
        waitFor("$16.00 left")
    }

    @Test
    fun anExpenseIsTakenOutOfABudgetWhichCountsOneAccount() {
        start(ReadyLayout.BUDGETS) {
            val bank = store.addSource("Bank").id()
            store.addSource("Cash")
            store.addBudgetPost("Life", BudgetPost(0, 10_000, today.withDayOfMonth(1)))
            store.addTransaction(Transaction(0, 2_500, Direction.EXPENSE, bank, today), Details("Repair"))
            store.addTransaction(Transaction(0, 900, Direction.EXPENSE, bank, today), Details("Lunch"))
        }
        waitFor("$66.00 left")
        open("Life")
        waitFor("Spending")
        val list = screen.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Repair", substring = true))
        // To the very end, so the row isn't under the tabs. From the middle, because the tabs would catch a swipe that starts on them.
        repeat(2) { list.performTouchInput { swipeUp(startY = centerY, endY = top) } }
        screen.waitForIdle()
        screen.onNodeWithText("Repair", substring = true).performClick()
        waitFor("Counts in these budgets. Tap one to leave it out")
        val life = screen.onNode(hasText("Life") and isSelectable())
        life.performScrollTo().assertIsSelected().performClick()
        life.assertIsNotSelected()
        save()
        waitFor("$91.00 left")
        assertEquals(2, book.ledger.transactions.count { it.direction == Direction.EXPENSE })

        // Then only what is paid in cash.
        screen.onNodeWithContentDescription("Edit budget").performClick()
        waitFor("Accounts that count")
        screen.onNode(hasText("All accounts") and isSelectable()).performScrollTo().assertIsSelected()
        screen.onNode(hasText("Cash") and isSelectable()).performScrollTo().performClick()
        screen.onNode(hasText("All accounts") and isSelectable()).assertIsNotSelected()
        save()
        waitFor("$100.00 left")
    }

    @Test
    fun aBudgetIsLookedAtByCategoryAndPeriod() {
        start(ReadyLayout.BUDGETS) {
            val bank = store.addSource("Bank").id()
            val food = store.addCategory("Food").id()
            val taxi = store.addCategory("Taxi").id()
            store.addBudgetPost("Life", BudgetPost(0, 10_000, today.withDayOfMonth(1).minusMonths(3)))
            store.addTransaction(Transaction(0, 2_500, Direction.EXPENSE, bank, today, categoryId = food))
            store.addTransaction(Transaction(0, 900, Direction.EXPENSE, bank, today, categoryId = taxi))
            store.addTransaction(Transaction(0, 4_200, Direction.EXPENSE, bank, today.minusMonths(1), categoryId = food))
        }
        open("Life")
        waitFor("Spending")
        fun find(what: SemanticsMatcher) = screen.onNode(hasScrollToNodeAction()).performScrollToNode(what)
        // Further than needed, so the row isn't under the tabs.
        find(hasText("Compare periods"))
        screen.onNode(hasText("Taxi") and isSelectable()).performClick()
        find(hasText("Spending · Taxi"))
        find(hasText("Today") and hasText("−$9.00"))
        // Another period, chosen in the chart that compares them.
        find(hasText("Transactions"))
        screen.onNodeWithContentDescription("Dec 1 – 31, 2026: $42.00").performClick()
        find(hasText("$58.00 left"))
        screen.onNodeWithText("Ended Dec 31, 2026").assertExists()
        screen.onNodeWithContentDescription("Next period").performClick()
        waitFor("$66.00 left")
    }

    /** The user looks at the start while an assistant changes it. The list must not hold on to what was first before. */
    @Test
    fun whatAnAssistantPutsAtTheTopIsSeen() {
        start(ReadyLayout.FULL) {
            store.addSource("Bank", 100_000)
            store.addBudgetPost("Life", BudgetPost(0, 10_000, today.withDayOfMonth(1)))
        }
        waitFor("Net worth")
        val full = spec(ReadyLayout.FULL)
        runBlocking { show((full.showing(LayoutPart.BUDGETS, LayoutScreen.START, top = true) as Step.Done).spec) }
        waitFor("Life")
        screen.onNodeWithText("Life").assertIsDisplayed()
        // Someone who is further down stays there.
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Recent"))
        runBlocking { show(full) }
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Life").fetchSemanticsNodes().isEmpty() }
        screen.onNodeWithText("Recent").assertIsDisplayed()
    }

    @Test
    fun theWidgetOpensItsBudget() {
        var life = 0L
        start(ReadyLayout.BASIC) {
            store.addSource("Bank")
            store.addBudgetPost("Fun", BudgetPost(0, 5_000, today.withDayOfMonth(1)))
            life = store.addBudgetPost("Life", BudgetPost(0, 10_000, today.withDayOfMonth(1))).id()
        }
        // Even if something covers the interface, and the layout has no budgets.
        openSettings()
        tappedBudget.value = life
        waitFor("$100.00 left")
        screen.onNodeWithText("Life").assertIsDisplayed()
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Spent this month")
        // One that was deleted since.
        tappedBudget.value = 99
        screen.waitUntil(30_000) { tappedBudget.value == null }
        screen.onNodeWithText("Spent this month").assertIsDisplayed()
    }

    @Test
    fun aBalanceIsCorrectedTransferredAndMerged() {
        start {
            store.addSource("Bank", 10_000)
            store.addSource("Cash")
        }
        tab("Accounts").performClick()
        waitFor("Lent and borrowed")
        open("Bank")
        waitFor("Balance · 0 transactions")
        screen.onNodeWithText("Correct balance").performClick()
        waitFor("What is in it right now?", substring = true)
        press("80.50")
        save()
        waitFor("Balance · 1 transaction")
        assertEquals(8_050, book.ledger.balance(1))

        screen.onNodeWithText("Transfer").performClick()
        press("30")
        screen.onNodeWithText("Expense").assertDoesNotExist()
        screen.onNodeWithText("Add transaction").assertDoesNotExist()
        // The first one is where the money comes from.
        chip("Cash", last = true)
        save()
        waitFor("Balance · 2 transactions")
        assertEquals(3_000, book.ledger.balance(2))

        screen.onNodeWithContentDescription("Edit source").performClick()
        screen.onNodeWithText("Merge into another source").performScrollTo().performClick()
        screen.onNode(hasText("Source")).performClick()
        screen.onAllNodesWithText("Cash").onLast().performClick()
        waitFor("Transfers between the two disappear, because no money moves anymore.")
        screen.onNodeWithText("Merge").performClick()
        waitFor("Lent and borrowed")
        assertEquals(listOf("Cash"), book.sourceNames.values.toList())
        assertEquals(8_050, book.ledger.balance(2))
    }

    @Test
    fun aSettingsTabHasTheToolsForTheData() {
        start(ReadyLayout.BASIC)
        runBlocking {
            val basic = spec(ReadyLayout.BASIC)
            val old = ScreenSpec("set_up", "Settings", null, listOf(ComponentSpec("data", ComponentType.SECTION_HEADER, label = "Data Management")))
            show(basic.copy(tabs = basic.tabs + TabSpec("set_up", TabIcon.SETTINGS), screens = basic.screens + old).tidied())
        }
        waitFor("Spent this month")
        screen.onNode(hasContentDescription("Settings") and isSelectable()).performClick()
        waitFor("Data Management")
        screen.onNodeWithText("Export everything as CSV").performScrollTo().performClick()
        waitFor("Saved")
        documents.saved = null
        screen.onNodeWithText("Export to Excel").performScrollTo().performClick()
        screen.waitUntil(30_000) { documents.saved != null }
        assertEquals("expense-tracker-$today.xlsx", documents.saved!!.first)
        screen.onNodeWithText("Backup and more settings").performScrollTo().performClick()
        waitFor("Automatic backup")
    }

    @Test
    fun aSummaryOfAnyPeriodIsSaved() {
        start {
            val bank = store.addSource("Bank", 10_000).id()
            store.addTransaction(Transaction(0, 50_000, Direction.INCOME, bank, LocalDate.of(2026, 5, 1)), Details("<b>Pay</b>"))
            store.addTransaction(Transaction(0, 2_000, Direction.EXPENSE, bank, LocalDate.of(2026, 6, 1)))
            store.addTransaction(Transaction(0, 700, Direction.EXPENSE, bank, today))
        }
        openSettings()
        waitFor("Your data")
        screen.onNode(hasText("Summary") and hasClickAction()).performScrollTo().performClick()
        // This year is chosen, as far as it has passed.
        waitFor("Jan 1 – 3, 2027")
        screen.onNodeWithText("$7.00").assertExists()
        screen.onNodeWithText("2026").performClick()
        waitFor("Jan 1 – Dec 31, 2026")
        listOf("$100.00", "$500.00", "$20.00", "$580.00").forEach { screen.onNodeWithText(it).assertExists() }

        screen.onNodeWithText("Save as web page").performScrollTo().performClick()
        waitFor("Saved")
        val (name, page) = documents.saved!!
        assertEquals("summary-2026-01-01-2026-12-31.html", name)
        assertEquals(listOf(true, true, true, false), listOf("<!DOCTYPE html>", "&lt;b&gt;Pay", "$580.00", "<b>Pay").map { it in page })

        documents.saved = null
        screen.onNodeWithText("Save as PDF").performScrollTo().performClick()
        screen.waitUntil(30_000) { documents.saved != null }
        assertEquals("summary-2026-01-01-2026-12-31.pdf", documents.saved!!.first)
        assertTrue(documents.saved!!.second.startsWith("%PDF"))

        // Any dates, also around a correction, which is said so that everything adds up.
        runBlocking { store.addTransaction(Transaction(0, 300, Direction.INCOME, 1, LocalDate.of(2026, 12, 9), Kind.CORRECTION)) }
        screen.onNodeWithText("Own dates…").performScrollTo().performClick()
        waitFor("From the first to the last day")
        listOf("December 5", "December 12").forEach { screen.onNode(hasContentDescription(it, substring = true) and hasClickAction()).performClick() }
        screen.onNodeWithText("OK").performClick()
        waitFor("Dec 5 – 12, 2026")
        listOf("$580.00", "$3.00", "$583.00").forEach { screen.onNodeWithText(it).assertExists() }
        screen.onNodeWithText("Saved").assertDoesNotExist()
        pressBack()
        waitFor("Your data")
    }

    /** All of its components are drawn. In two tests, because a slow emulator needs over ten minutes for both. */
    private fun openEveryScreen() = ReadyLayout.entries.map(::spec).forEach { layout ->
        layout.screens.forEach { target ->
            shown.value = null
            screen.waitForIdle()
            // Both ways to show currencies, taking turns.
            val currencies = CurrencyMode.entries[layout.screens.indexOf(target) % 2]
            runBlocking { show(layout.startingAt(target).copy(currencies = currencies)) }
            // A new start, because the app stays on the tab it is on.
            shown.value = layout.toJson() + target.id
            waitFor(target.title)
            if (target.form == null) {
                screen.onNode(hasScrollToNodeAction()).performTouchInput { repeat(3) { swipeUp() } }
            }
        }
    }

    @Test
    fun everyScreenOfEveryLayoutCanBeShown() {
        start()
        openEveryScreen()
    }

    @Test
    fun everyScreenOfEveryLayoutCanBeShownWithData() {
        start {
            addSomeOfEverything()
            addOtherCurrencies()
        }
        openEveryScreen()
    }

    /** Amounts in different currencies can't be added up, so anything that tries crashes. */
    private suspend fun addOtherCurrencies() {
        store.saveRates(mapOf("IDR" to BigDecimal(16_000)), LocalDate.now())
        val bank = book.ledger.sources.first().id
        val rupiah = store.addSource("Rupiah", 1_000_000_00, "IDR").id()
        // There is no rate for this one.
        val yen = store.addSource("Yen", 1_000_00, "JPY").id()
        store.addBudgetPost("In rupiah", BudgetPost(0, 1_000_000_00, today.withDayOfMonth(1), currency = "IDR")).id()
        store.addTransaction(Transaction(0, 10_00, Direction.TRANSFER, bank, today, toSourceId = rupiah, arrived = 159_000_00)).id()
        for (source in listOf(rupiah, yen)) {
            store.addTransaction(Transaction(0, 5_000_00, Direction.EXPENSE, source, today)).id()
            store.addTransaction(Transaction(0, 7_000_00, Direction.INCOME, source, today.minusMonths(1))).id()
            store.addTransaction(Transaction(0, 9_000_00, Direction.EXPENSE, source, today, Kind.LENT), Details(person = "Sam")).id()
            store.addTransaction(Transaction(0, 900_00, Direction.EXPENSE, source, today, Kind.UPCOMING, dueDate = today, paid = false)).id()
        }
    }

    /** An account and a budget in another currency, money exchanged between accounts, and the totals in either one. */
    @Test
    fun severalCurrencies() {
        start {
            store.saveRates(mapOf("IDR" to BigDecimal(16_000)), LocalDate.now())
            store.addSource("Bank", 1_000_00)
        }
        // Nothing about currencies until someone wants it.
        tab("Accounts").performClick()
        waitFor("Bank")
        screen.onAllNodesWithText("Add").onFirst().performClick()
        waitFor("Starting balance")
        screen.onNodeWithText("USD · US Dollar").assertDoesNotExist()
        screen.onNodeWithContentDescription("Back").performClick()
        openSettings()
        waitFor("Currencies")
        screen.onNodeWithText("Currencies").performScrollTo().performClick()
        waitFor("Everything is shown in USD")
        screen.onNode(isToggleable()).performClick()
        waitFor("None needed yet", substring = true)
        repeat(3) { screen.onNodeWithContentDescription("Back").performClick() }
        waitFor("Bank")
        screen.onAllNodesWithText("Add").onFirst().performClick()
        waitFor("Starting balance")
        type("Name", "Rupiah")
        screen.onNodeWithText("USD · US Dollar").performClick()
        waitFor("Search")
        screen.onNode(hasSetTextAction() and hasText("Search")).performTextInput("rupiah")
        waitFor("Indonesian Rupiah")
        screen.onNodeWithText("Indonesian Rupiah").performClick()
        waitFor("IDR · Indonesian Rupiah")
        screen.onNodeWithText("1 USD = Rp\u00a016,000").performScrollTo().assertIsDisplayed()
        amount("Starting balance", "160000")
        save()
        waitFor("Rp\u00a0160,000")
        screen.onNodeWithText("≈ $10.00").assertExists()
        assertEquals("IDR", book.currencyOf(book.ledger.sources.last().id))

        // The user knows what really arrived, which is less than the public rate says.
        screen.onNodeWithText("Bank").performClick()
        waitFor("Transfer")
        screen.onNodeWithText("Transfer").performClick()
        waitFor("From")
        press("100")
        hideKeypad()
        screen.onAllNodes(hasText("Rupiah") and isSelectable()).onLast().performScrollTo().performClick()
        waitFor("Arrives in Rupiah")
        screen.onNodeWithText("Rp\u00a01,600,000").assertExists()
        screen.onNodeWithText("Arrives in Rupiah").performScrollTo().performClick()
        waitFor("Done")
        repeat(7) { screen.onAllNodes(hasContentDescription("Delete the last digit")).onLast().performClick() }
        press("1590000")
        screen.onNodeWithText("Done").performClick()
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Done").fetchSemanticsNodes().isEmpty() }
        save()
        waitFor("+Rp\u00a01,590,000", substring = true)
        assertEquals(listOf(900_00L, 1_750_000_00L), book.ledger.sources.map { book.ledger.balance(it.id) })
        screen.onNodeWithContentDescription("Back").performClick()

        // 900 + 1,750,000 / 16,000
        tab("Home").performClick()
        waitFor("$1,009.38")
        screen.onNode(hasText("IDR") and isSelectable()).performClick()
        waitFor("Rp\u00a016,150,000")
        assertEquals(900_00, book.ledger.balance(book.ledger.sources.first().id))
        screen.onNode(hasText("USD") and isSelectable()).performClick()
        waitFor("$1,009.38")

        // A budget is converted when its currency changes.
        runBlocking { store.addBudgetPost("Food", BudgetPost(0, 100_00, today.withDayOfMonth(1))) }
        tab("Budgets").performClick()
        open("Food")
        screen.onNodeWithContentDescription("Edit budget").performClick()
        waitFor("$100.00")
        screen.onNodeWithText("USD · US Dollar").performClick()
        waitFor("Indonesian Rupiah")
        screen.onNodeWithText("Indonesian Rupiah").performClick()
        waitFor("Rp\u00a01,600,000")
        save()
        waitFor("Rp\u00a01,600,000 left")
        assertEquals("IDR" to 1_600_000_00L, book.ledger.budgets.single().let { it.currency to it.limit })

        // Back to one currency: everything in it, with what it really is next to it. No record changes.
        val before = book.ledger
        runBlocking { interfaces.setCurrencies(CurrencyMode.SINGLE) }
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("$100.00 left")
        tab("Accounts").performClick()
        waitFor("≈ $109")
        screen.onNodeWithText("Rp\u00a01,750,000").assertExists()
        tab("Home").performClick()
        waitFor("$1,009.38")
        screen.onNode(hasText("IDR") and isSelectable()).assertDoesNotExist()
        assertTrue(before === book.ledger)
    }

    /** Without a connection, totals say what they leave out, and the user's own rate is enough. */
    @Test
    fun aMissingRateIsSaidAndCanBeEntered() {
        start {
            store.addSource("Bank", 1_000_00)
            store.addSource("Yen", 15_000_00, "JPY")
        }
        waitFor("$1,000.00")
        screen.onNodeWithText("Not in the totals: JPY has no exchange rate").assertIsDisplayed()
        screen.onNodeWithText("Check").performClick()
        waitFor("No exchange rate for JPY yet", substring = true)
        screen.onNodeWithText("Enter one").performClick()
        waitFor("What is 1 JPY in USD?")
        screen.onNodeWithText("The other way around").performClick()
        waitFor("What is 1 USD in JPY?")
        press("150")
        screen.onNodeWithText("Save").performClick()
        waitFor("Your own rate")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("$1,100.00")
        screen.onNodeWithText("Not in the totals", substring = true).assertDoesNotExist()
    }

    /** Only [first] and the screens that can be opened from it. */
    private fun InterfaceSpec.startingAt(first: ScreenSpec): InterfaceSpec {
        val reached = linkedSetOf(first)
        var size = 0
        while (reached.size > size) {
            size = reached.size
            reached += reached.flatMap { it.components }.mapNotNull { it.opens }.map { screen(it)!! }
        }
        // Every interface needs a form for transactions.
        val form = screens.first { it.form?.entity == Entity.TRANSACTION }.takeIf { reached.none { it.form?.entity == Entity.TRANSACTION } }
        return copy(
            tabs = listOfNotNull(TabSpec(first.id, TabIcon.HOME), form?.let { TabSpec(it.id, TabIcon.WALLET) }),
            screens = reached.toList() + listOfNotNull(form),
        )
    }

    private suspend fun addSomeOfEverything() {
        val bank = store.addSource("Bank", 100_000).id()
        val cash = store.addSource("Cash").id()
        val food = store.addCategory("Food").id()
        val post = store.addBudgetPost("Life", BudgetPost(0, 1_000, today.minusMonths(1), rule = CategoryRule.Chosen)).id()
        store.addTransaction(Transaction(0, 1_500, Direction.EXPENSE, bank, today, categoryId = food, budgetPostId = post))
        store.addTransaction(Transaction(0, 500, Direction.TRANSFER, bank, today, toSourceId = cash))
        store.addTransaction(Transaction(0, 900, Direction.INCOME, bank, today))
        store.addTransaction(Transaction(0, 300, Direction.EXPENSE, bank, today, Kind.LENT), Details(person = "Sam"))
        store.addTransaction(
            Transaction(0, 70, Direction.EXPENSE, bank, today, Kind.UPCOMING, dueDate = today.minusDays(1), paid = false),
        )
    }

    /** However a budget is added, it is the same form. */
    @Test
    fun thereIsOneFormForANewBudget() {
        start(ReadyLayout.BUDGETS)
        val card = ComponentSpec("budgets", ComponentType.BUDGET_CARD)
        fun show(vararg home: ComponentSpec) = runBlocking {
            val layout = spec(ReadyLayout.BUDGETS)
            val form = ScreenSpec("add_budget", "Plan", FormSpec(Entity.BUDGET), listOf(ComponentType.NAME_FIELD, ComponentType.SPENDING_LIMIT_FIELD, ComponentType.BUDGET_PERIOD_FIELD).map { ComponentSpec(it.name, it) })
            show(layout.copy(screens = layout.screens.map { if (it.id == "home") it.copy(components = home.toList() + it.components.filter { old -> old.type == ComponentType.ACTION_BUTTON }) else it } + form))
        }
        waitFor("Budgets")
        screen.onAllNodesWithText("Add").onFirst().performClick()
        waitFor("Spending limit")
        // The form of this layout has no dates, but adding has to look like editing.
        screen.onNodeWithText("Start date").assertExists()
        screen.onNodeWithContentDescription("Back").performClick()

        // A button next to it does the same, so the list needs none.
        show(card, ComponentSpec("new", ComponentType.ACTION_BUTTON, label = "Plan a budget", opens = "add_budget"))
        waitFor("Plan a budget")
        screen.onNodeWithText("Add").assertDoesNotExist()
        screen.onNodeWithText("Plan a budget").performClick()
        waitFor("Spending limit")
        screen.onNodeWithText("Start date").assertExists()
    }

    @Test
    fun aListWithoutALinkCanStillAddItems() {
        start(ReadyLayout.BASIC)
        runBlocking {
            val basic = spec(ReadyLayout.BASIC)
            val lists = listOf(ComponentSpec("bills", ComponentType.BILL_LIST), ComponentSpec("budgets", ComponentType.BUDGET_CARD))
            show(basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = lists) else it.copy() }, tabs = basic.tabs + TabSpec("add_expense", TabIcon.WALLET)))
        }
        waitFor("Budgets")
        screen.onAllNodesWithText("Add").onLast().performClick()
        waitFor("Add budget")
        type("Name", "Life")
        amount("Spending limit", "10")
        save()
        waitFor("$0.00 of $10.00")
        screen.onAllNodesWithText("Add").onFirst().performClick()
        waitFor("Due date")
    }

    @Test
    fun askedItemIsPickedAndAskedAgainAfterDeleting() {
        start(layout = ReadyLayout.BASIC) { store.addBudgetPost("Life", BudgetPost(0, 1_000, today)) }
        val card = ComponentSpec("life", ComponentType.BUDGET_CARD, budget = ItemRef.AskUser)
        runBlocking {
            val basic = spec(ReadyLayout.BASIC)
            show(basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = listOf(card) + it.components) else it }))
        }
        waitFor("Choose a budget")
        screen.onNodeWithText("Choose a budget").performClick()
        screen.onNodeWithText("Life").performClick()
        waitFor("$0.00 of $10.00")
        screen.onNodeWithText("Life").performClick()
        screen.onNodeWithContentDescription("Edit budget").performClick()
        screen.onNodeWithContentDescription("Delete").performClick()
        screen.onNodeWithText("Delete").performClick()
        waitFor("Choose a budget")
    }

    private fun answer(message: String, spec: InterfaceSpec? = null) {
        val result = if (spec == null) "answer" else "interface"
        answers += AiResult.Success("""{"language":"English","plan":"","result":"$result","message":"$message","spec":${spec?.toJson()}}""")
    }

    private fun say(text: String) {
        screen.onNode(hasSetTextAction()).performTextInput(text)
        screen.onNodeWithContentDescription("Send").performClick()
    }

    @Test
    fun chatAddsPicksRemovesAndUndoes() {
        val card = ComponentSpec("life", ComponentType.BUDGET_CARD, budget = ItemRef.AskUser)
        val basic = spec(ReadyLayout.BASIC)
        val withCard = basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = listOf(card) + it.components) else it })
        vault.hasKey.value = true
        start(ReadyLayout.BASIC) { store.addBudgetPost("Life", BudgetPost(0, 1_000, today)) }

        answer("I added a budget card.", withCard)
        screen.onNodeWithContentDescription("Assistant").performClick()
        say("Add a card for my Life budget")
        waitFor("Added: Budget")
        screen.onNodeWithText("Choose a budget").performClick()
        screen.onNodeWithText("Life").performClick()
        screen.onNodeWithText("Show me").performClick()
        waitFor("$0.00 of $10.00")

        answer("I removed it.", basic)
        screen.onNodeWithContentDescription("Assistant").performClick()
        say("Remove it")
        waitFor("This would remove something")
        assertEquals(withCard.withItem("life", Parameter.BUDGET, ItemRef.Item(Entity.BUDGET, 1)), interfaces.saved.value!!.spec)
        screen.onNodeWithText("Apply").performClick()
        waitFor("Removed: Budget")
        assertEquals(basic, interfaces.saved.value!!.spec)
        screen.onNodeWithText("Undo").performClick()
        waitFor("Undone")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("$0.00 of $10.00")
    }

    /** What the app itself says needs no report. */
    @Test
    fun anAnswerOfTheAiCanBeReported() {
        val basic = spec(ReadyLayout.BASIC)
        vault.hasKey.value = true
        start(ReadyLayout.BASIC)
        screen.onNodeWithContentDescription("Assistant").performClick()
        screen.onNodeWithContentDescription("What can this app do?").performClick()
        waitFor("This is everything.", substring = true)
        screen.onNodeWithContentDescription("Report this answer").assertDoesNotExist()

        answer("Something rude.", null)
        say("Hello")
        waitFor("Something rude.")
        screen.onNodeWithContentDescription("Report this answer").performClick()
        screen.onNodeWithText("Write an email").assertIsDisplayed()
        screen.onNodeWithText("Cancel").performClick()
        screen.onNodeWithText("Report this answer?").assertDoesNotExist()
        assertEquals(basic, interfaces.saved.value!!.spec)
    }

    /** The part that tells the page which budget it is for is picked like everything else. */
    @Test
    fun thePageOfOneBudgetIsChangedInTheChat() {
        val budgets = spec(ReadyLayout.BUDGETS)
        val page = ScreenSpec(
            "trip_page", "Trip page", null,
            // An ID that the app uses for its own list must not get in the way.
            listOf(ComponentSpec("list", ComponentType.BUDGET_PERIODS), ComponentSpec("trip", ComponentType.BUDGET_PROGRESS, budget = ItemRef.AskUser)),
        )
        vault.hasKey.value = true
        start(ReadyLayout.BUDGETS) {
            val bank = store.addSource("Bank", 100_000).id()
            val food = store.addCategory("Food").id()
            store.addBudgetPost("Trip", BudgetPost(0, 10_000, today.minusMonths(1).withDayOfMonth(1)))
            store.addTransaction(Transaction(0, 2_500, Direction.EXPENSE, bank, today, categoryId = food), Details("Ferry"))
            store.addTransaction(Transaction(0, 1_500, Direction.EXPENSE, bank, today), Details("Map"))
        }
        // As it is without anything in the interface.
        screen.onNodeWithText("Trip").performClick()
        waitFor("Spending")
        screen.onNodeWithContentDescription("Back").performClick()

        answer("I changed the page of that budget.", budgets.copy(screens = budgets.screens + page))
        screen.onNodeWithContentDescription("Assistant").performClick()
        say("For my trip budget I only need the earlier months and what is left")
        // It names what would go, so nothing is lost by accident.
        waitFor("This would remove something")
        listOf("Removed: Spending", "Removed: By category", "Removed: Transactions").forEach { screen.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        screen.onNodeWithText("Apply").performScrollTo().performClick()
        waitFor("Added: Trip page")
        screen.onNodeWithText("Choose a budget").performClick()
        screen.onNodeWithText("Trip").performClick()
        screen.onNodeWithText("Show me").performClick()
        screen.onNodeWithText("Trip").performClick()
        waitFor("$60.00 left")
        screen.onNodeWithText("Spending").assertDoesNotExist()
        screen.onNodeWithText("By category").assertDoesNotExist()
        screen.onNodeWithText("Compare periods").assertIsDisplayed()
        // What the interface says nothing about is still there.
        screen.onNodeWithContentDescription("Edit budget").assertIsDisplayed()
        screen.onNodeWithText("Ferry", substring = true).assertDoesNotExist()

        // With them, they come last, wherever they are in the interface.
        val withList = page.copy(components = listOf(ComponentSpec("t", ComponentType.TRANSACTION_LIST, label = "What it was", limit = 1)) + page.components.map { if (it.id == "trip") it.copy(budget = ItemRef.Item(Entity.BUDGET, 1)) else it })
        runBlocking { show(budgets.copy(screens = budgets.screens + withList)) }
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Map", substring = true))
        screen.onNodeWithText("What it was").assertExists()
        screen.onNodeWithText("Ferry", substring = true).assertDoesNotExist()
    }

    @Test
    fun thePagesOfAccountsAndCategoriesCanBeDifferent() {
        val full = spec(ReadyLayout.FULL)
        val pages = listOf(
            ScreenSpec("account", "Account", null, listOf(ComponentSpec("list", ComponentType.SOURCE_CHART), ComponentSpec("filters", ComponentType.SOURCE_BALANCE), ComponentSpec("t", ComponentType.TRANSACTION_LIST, limit = 1))),
            ScreenSpec("category", "Category", null, listOf(ComponentSpec("total", ComponentType.CATEGORY_TOTAL))),
        )
        start {
            val bank = store.addSource("Bank", 100_000).id()
            val food = store.addCategory("Food").id()
            store.addTransaction(Transaction(0, 2_500, Direction.EXPENSE, bank, today.minusDays(1), categoryId = food), Details("Ferry"))
            store.addTransaction(Transaction(0, 1_500, Direction.EXPENSE, bank, today, categoryId = food), Details("Map"))
        }
        runBlocking { show(full.copy(screens = full.screens + pages)) }
        screen.onNode(hasContentDescription("Accounts") and isSelectable()).performClick()
        screen.onNodeWithText("Bank").performClick()
        waitFor("Balance over time")
        // The balance is about everything, also when the list isn't.
        screen.onNodeWithText("$960.00").assertExists()
        screen.onNodeWithText("Balance · 2 transactions").assertExists()
        screen.onNodeWithText("Transfer").assertDoesNotExist()
        screen.onNodeWithText("Date").assertDoesNotExist()
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Map", substring = true))
        screen.onNodeWithText("Ferry", substring = true).assertDoesNotExist()
        screen.onNodeWithContentDescription("Edit source").assertIsDisplayed()
    }

    /** On the phone, without a key. */
    @Test
    fun aLineFillsInTheFormWhileItIsWritten() {
        start(ReadyLayout.BASIC) {
            store.addSource("Bank")
            store.addSource("Cash")
            store.addCategory("Food")
            store.addCategory("Coffee")
        }
        screen.onNodeWithText("Add expense").performClick()
        waitFor(LINE)
        screen.onNodeWithText(LINE).performTextInput("lunch 12.50 from cash")
        waitFor("$12.50")
        screen.onNodeWithText("Food").assertIsSelected()
        screen.onNodeWithText("Cash").assertIsSelected()
        screen.onNodeWithContentDescription("Let the AI read it").assertDoesNotExist()
        // Chosen by hand, and it stays while the line goes on.
        screen.onNodeWithText("Bank").performScrollTo().performClick()
        screen.onNodeWithText("lunch 12.50 from cash").performScrollTo().performTextInput(" with Ana yesterday, coffee 3 cash")
        waitFor("1 more comes after you save this one.")
        screen.onNodeWithText("Bank").assertIsSelected()
        // This layout's form leaves the date and the notes out, but they were filled in.
        screen.onNodeWithText("Yesterday").assertIsSelected()
        screen.onNodeWithText("lunch with Ana").assertExists()
        save()
        waitFor("$3")
        assertEquals(1250L to today.minusDays(1), book.ledger.transactions.single().let { it.amount to it.date })
        assertEquals("lunch with Ana", book.details.values.single().notes)
        screen.onNodeWithText("Coffee").assertIsSelected()
        save()
        waitFor("Spent this month")
        assertEquals(listOf(1250L, 300L), book.ledger.transactions.map { it.amount })
        assertEquals(listOf("Bank", "Cash"), book.ledger.transactions.map { book.sourceNames[it.sourceId] })
    }

    /** Over the screen the user is on, by holding what adds something. */
    @Test
    fun holdingTheAddButtonOpensTheQuickEntry() {
        start {
            store.addSource("Bank")
            store.addSource("Cash")
            store.addCategory("Food")
        }
        // Home has a button of its own, which can be held as well. At first there is only the box.
        screen.onNodeWithText("Add transaction").performTouchInput { longClick() }
        waitFor(BOX)
        screen.onNodeWithText("Revise").assertDoesNotExist()
        spoken = "lunch twelve fifty"
        screen.onNodeWithContentDescription("Say it").performClick()
        waitFor("$12.50")
        screen.onNodeWithText("Food").assertExists()
        // A correction is written like in a talk, and only changes what it names.
        screen.onNodeWithText(CORRECTION).performTextInput("no, 13 from bank")
        screen.onNodeWithContentDescription("Send").performClick()
        waitFor("$13.00")
        assertEquals(emptyList<Transaction>(), book.ledger.transactions)
        screen.onNodeWithText("Add").performClick()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 1 }
        assertEquals(1300L to "Bank", book.ledger.transactions.single().let { it.amount to book.sourceNames[it.sourceId] })
        assertEquals("Food", book.categoryNames[book.ledger.transactions.single().categoryId])
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Revise").fetchSemanticsNodes().isEmpty() }

        // The app's own button, from a list. Several at once, with a change by hand.
        screen.onNode(hasContentDescription("History") and isSelectable()).performClick()
        screen.onNodeWithContentDescription("Add transaction").performTouchInput { longClick() }
        waitFor(BOX)
        screen.onNodeWithText(BOX).performTextInput("hello")
        screen.onNodeWithContentDescription("Send").performClick()
        waitFor("I found no amount. Add one, such as 45k.")
        screen.onNodeWithText("hello").performTextReplacement("coffee 3 yesterday, bus 2")
        screen.onNodeWithContentDescription("Send").performClick()
        waitFor("Add all 2")
        screen.onAllNodesWithText("Bank").onLast().performClick()
        screen.onNodeWithText("Cash").performClick()
        screen.onNodeWithText("Add all 2").performClick()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 3 }
        assertEquals(listOf("Bank", "Cash", "Bank"), book.ledger.transactions.map { book.sourceNames[it.sourceId] })
        assertEquals(today.minusDays(1), book.ledger.transactions[1].date)
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Revise").fetchSemanticsNodes().isEmpty() }

        // Everything else is in the form.
        screen.onNodeWithContentDescription("Add transaction").performTouchInput { longClick() }
        waitFor(BOX)
        screen.onNodeWithText(BOX).performTextInput("tea 4")
        screen.onNodeWithContentDescription("Send").performClick()
        waitFor("$4.00")
        screen.onNodeWithText("Revise").performClick()
        screen.onNode(hasSetTextAction() and hasText("tea 4")).performTextReplacement("tea 5 cash")
        screen.onNodeWithContentDescription("Send").performClick()
        waitFor("$5.00")
        screen.onNodeWithText("All fields").performClick()
        waitFor("Save")
        screen.onNodeWithText("Cash").assertIsSelected()
        save()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 4 }
        assertTrue(quickEntry.state.value.knowsHold)
    }

    @Test
    fun severalTransactionsArePickedExportedAndDeleted() {
        start {
            val bank = store.addSource("Bank").id()
            listOf("Tea", "Rent", "Taxi").forEachIndexed { i, note -> store.addTransaction(Transaction(0, 100L * (i + 1), Direction.EXPENSE, bank, today), Details(note)) }
        }
        screen.onNode(hasContentDescription("History") and isSelectable()).performClick()
        waitFor("Tea", substring = true)
        fun row(note: String) = screen.onNode(hasText(note, substring = true) and (hasClickAction() or isToggleable()))
        row("Tea").performTouchInput { longClick() }
        waitFor("1 selected")
        // A tap picks another one instead of opening it.
        row("Taxi").performClick()
        waitFor("2 selected")
        screen.onNodeWithText("−$4.00").assertExists()
        screen.onNodeWithContentDescription("Add transaction").assertDoesNotExist()

        screen.onNodeWithContentDescription("Export the selected ones").performClick()
        screen.onNodeWithText("As CSV").performClick()
        screen.waitUntil(30_000) { documents.saved != null }
        assertEquals("transactions-$today.csv", documents.saved!!.first)
        val saved = documents.saved!!.second
        assertEquals(listOf(true, true, false), listOf("Tea", "Taxi", "Rent").map { it in saved })
        screen.waitUntil(30_000) { screen.onAllNodesWithText("2 selected").fetchSemanticsNodes().isEmpty() }

        documents.saved = null
        row("Rent").performTouchInput { longClick() }
        waitFor("1 selected")
        screen.onNodeWithContentDescription("Export the selected ones").performClick()
        screen.onNodeWithText("As Excel").performClick()
        screen.waitUntil(30_000) { documents.saved != null }
        assertEquals("transactions-$today.xlsx", documents.saved!!.first)
        screen.waitUntil(30_000) { screen.onAllNodesWithText("1 selected").fetchSemanticsNodes().isEmpty() }

        row("Tea").performTouchInput { longClick() }
        waitFor("1 selected")
        screen.onNodeWithContentDescription("Select all").performClick()
        waitFor("3 selected")
        row("Rent").performClick()
        waitFor("2 selected")
        screen.onNodeWithContentDescription("Delete").performClick()
        waitFor("Delete 2 transactions?")
        assertEquals(3, book.ledger.transactions.size)
        screen.onNodeWithText("Delete").performClick()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 1 }
        assertEquals("Rent", book.details.values.single().notes)
        waitFor("History")
    }

    @Test
    fun settingsAreChangedInTheChat() {
        vault.hasKey.value = true
        start(ReadyLayout.BASIC)
        fun settings(message: String, vararg wishes: String) = AiResult.Success(
            """{"language":"English","plan":"","result":"settings","message":"$message","spec":null,"settings":[${wishes.joinToString { it.split(' ').let { (setting, value) -> """{"setting":"$setting","value":"$value"}""" } }}]}""",
        )
        answers += settings("Shaking opens it now.", "shake on")
        screen.onNodeWithContentDescription("Assistant").performClick()
        say("open it when I shake")
        waitFor("Shake the phone to open it: On")
        assertTrue(quickEntry.state.value.shake)
        screen.onNodeWithText("Undo").performClick()
        waitFor("Undone")
        assertFalse(quickEntry.state.value.shake)

        // The real switch, right in the chat, and nothing happens before the user uses it.
        answers += settings("You can turn it on below.", "gemini_nano on", "folder_backup on")
        say("use the AI on my phone, and back up")
        waitFor("Read lines on this phone")
        assertFalse(nano.state.value.on)
        screen.onNodeWithText("Choose a folder").assertExists()
        screen.onNodeWithText("Read lines on this phone").performScrollTo().performClick()
        waitFor("This phone can download it. It can be large, so use Wi-Fi.")
        assertTrue(nano.state.value.on)
    }

    /** The chat is for the layout. A payment goes to the form, where the AI can read it as well. */
    @Test
    fun aPaymentToldInTheChatOpensTheForm() {
        vault.hasKey.value = true
        start(ReadyLayout.BASIC) {
            store.addSource("Cash")
            store.addCategory("Food")
        }
        answers += AiResult.Success("""{"language":"English","plan":"","result":"transaction","message":"You can check it in the form.","spec":null}""")
        screen.onNodeWithContentDescription("Assistant").performClick()
        say("three lunches at 4 each")
        waitFor("Open the form")
        screen.onNodeWithText("Open the form").performClick()
        waitFor("Add transaction")
        answers += AiResult.Failure(AiFailure.OFFLINE)
        answers += AiResult.Success(
            """{"transactions":[{"amount":12,"currency":null,"direction":"expense","kind":"default","category_guesses":["Meals","food"],
                "source_guesses":[],"to_source_guesses":[],"person":null,"notes":"three lunches","date":null}]}""",
        )
        screen.onNodeWithContentDescription("Let the AI read it").performClick()
        waitFor("No connection", substring = true)
        screen.onNodeWithContentDescription("Let the AI read it").performClick()
        waitFor("$12")
        screen.onNodeWithText("Food").assertIsSelected()
        assertEquals(0, book.ledger.transactions.size)
        save()
        waitFor("Spent this month")
        assertEquals(1200, book.ledger.transactions.single().amount)
        assertEquals("three lunches", book.details.values.single().notes)
    }

    @Test
    fun chatWithoutAKeyThenWithAWrongOne() {
        start(ReadyLayout.BASIC)
        screen.onNodeWithContentDescription("Assistant").performClick()
        waitFor("With an AI, you can change the layout", substring = true)
        screen.onNodeWithText("Connect the AI").performClick()
        waitFor("Continue without AI")
        screen.onNodeWithText("Connect").performScrollTo().performClick()
        screen.onNodeWithText("This doesn't look like an API key", substring = true).assertExists()
        screen.onNode(hasSetTextAction()).performScrollTo().performTextInput("example-key-0123456789")
        screen.onNodeWithText("Connect").performScrollTo().performClick()
        waitFor("What should change?")

        answers += AiResult.Failure(AiFailure.INVALID_KEY)
        answer("Hello")
        say("Hi")
        waitFor("Try again")
        screen.onNodeWithText("Try again").performClick()
        waitFor("Hello")
    }

    @Test
    fun anotherServiceIsConnectedWithItsModel() {
        start(ReadyLayout.BASIC)
        screen.onNodeWithContentDescription("Assistant").performClick()
        waitFor("Connect the AI")
        screen.onNodeWithText("Connect the AI").performClick()
        waitFor("What is sent to Google Gemini")
        choose("AI service", "OpenRouter")
        waitFor("What is sent to OpenRouter")
        screen.onNodeWithText("gpt-6-luna").performScrollTo().performClick()
        screen.onNode(hasSetTextAction() and hasText("API key")).performScrollTo().performTextInput("example-key-0123456789")
        screen.onNodeWithText("Connect").performScrollTo().performClick()
        waitFor("What should change?")
        assertEquals(AiSetup(AiService.OPENROUTER, "openai/gpt-6-luna"), vault.setup.value)

        screen.onNodeWithContentDescription("Settings").performClick()
        waitFor("Connected to OpenRouter")
        screen.onNodeWithText("Change model").performScrollTo().performClick()
        screen.onNode(hasSetTextAction() and hasText("Model")).performTextReplacement("some/model")
        screen.onNodeWithText("Use").performClick()
        waitFor("Model: some/model")

        // Another gateway needs its own address, and never gets the old key.
        screen.onNodeWithText("Replace key").performScrollTo().performClick()
        choose("AI service", "Another gateway")
        type("Base URL", "http://example.com/v1")
        type("Model", "small")
        type("API key", "example-key-0123456789")
        screen.onNodeWithText("Connect").performScrollTo().performClick()
        screen.onNodeWithText("Enter the base URL", substring = true).assertExists()
        assertEquals(AiService.OPENROUTER, vault.setup.value.service)
        screen.onNode(hasSetTextAction() and hasText("Base URL")).performScrollTo().performTextReplacement("https://example.com/v1")
        screen.onNodeWithText("Connect").performScrollTo().performClick()
        waitFor("Connected to Another gateway")
        assertEquals(AiSetup(AiService.OTHER, "small", "https://example.com/v1/chat/completions"), vault.setup.value)
    }

    private fun openSettings() {
        screen.onNodeWithContentDescription("Assistant").performClick()
        screen.onNodeWithContentDescription("Settings").performClick()
    }

    @Test
    fun geminiNanoReadsALineOnceItIsTurnedOn() {
        start(ReadyLayout.BASIC) {
            store.addSource("Cash")
            store.addCategory("Food")
        }
        openSettings()
        waitFor("Gemini Nano, on this phone")
        // Opening the settings starts nothing of Google's.
        assertEquals(emptyList<String>(), nanoModel.used)
        screen.onNodeWithText("Read lines on this phone").performScrollTo().performClick()
        waitFor("This phone can download it. It can be large, so use Wi-Fi.")
        screen.onNodeWithText("Download").performScrollTo().performClick()
        waitFor("Ready.")
        screen.onNodeWithContentDescription("Back").performClick()
        screen.onNodeWithContentDescription("Back").performClick()

        waitFor("Add expense")
        screen.onNodeWithText("Add expense").performClick()
        waitFor(LINE)
        screen.onNodeWithText(LINE).performTextInput("dinner 120 shared by 4")
        waitFor("$120")
        // What doesn't follow from the line changes nothing.
        nanoModel.answer = NanoAnswer.Text("""[{"amount":12,"type":"expense","notes":"dinner"}]""")
        screen.onNodeWithContentDescription("Let the AI read it").performClick()
        waitFor("The AI couldn't make sure of the amounts, so nothing was changed. Check them yourself, or write it differently.")
        screen.onNodeWithText("$120").assertExists()
        nanoModel.answer = NanoAnswer.Text("""```json [{"amount":30,"type":"expense","notes":"dinner"}] ```""")
        screen.onNodeWithContentDescription("Let the AI read it").performClick()
        waitFor("$30")
        screen.onNodeWithText("Read by Gemini Nano. Check the amount.").assertExists()
        screen.onNodeWithText("Food").assertIsSelected()
        save()
        waitFor("Spent this month")
        assertEquals(3000L, book.ledger.transactions.single().amount)

        // What is said is read without a tap.
        screen.onNodeWithText("Add expense").performClick()
        waitFor(LINE)
        spoken = "two coffees at 4 each"
        nanoModel.answer = NanoAnswer.Text("""[{"amount":8,"type":"expense","notes":"coffees"}]""")
        screen.onNodeWithContentDescription("Say it").performClick()
        waitFor("$8")
        save()
        waitFor("Spent this month")
        assertEquals(listOf(3000L, 800L), book.ledger.transactions.map { it.amount })

        openSettings()
        waitFor("Gemini Nano, on this phone")
        screen.onNodeWithText("Read lines on this phone").performScrollTo().performClick()
        screen.waitUntil(5_000) { !nano.state.value.on }
    }

    @Test
    fun aTimeIsFilledInOrChosen() {
        start(ReadyLayout.FULL) { store.addSource("Cash") }
        open("Add transaction")
        waitFor(LINE)
        screen.onNodeWithText("Now").assertExists()
        screen.onNodeWithText(LINE).performTextInput("lunch 12 cash")
        waitFor("$12")
        save()
        waitFor("Add transaction")
        val first = book.ledger.transactions.single()
        assertTrue(book.details.getValue(first.id).time != null)

        open("Add transaction")
        waitFor(LINE)
        screen.onNodeWithText(LINE).performTextInput("dinner 19:30 yesterday 20 cash")
        waitFor("7:30", substring = true)
        save()
        waitFor("Add transaction")
        val second = book.ledger.transactions.last()
        assertEquals(LocalTime.of(19, 30), book.details.getValue(second.id).time)

        // In the list, and it can be taken away again.
        screen.onNode(hasContentDescription("History") and isSelectable()).performClick()
        waitFor("7:30", substring = true)
        screen.onNode(hasText("7:30", substring = true) and hasClickAction()).performClick()
        waitFor("Save")
        screen.onNode(hasText("7:30", substring = true) and hasClickAction()).performScrollTo().performClick()
        waitFor("Clear")
        screen.onNodeWithText("Clear").performClick()
        waitFor("Add time")
        screen.onNodeWithText("Add time").performScrollTo().performClick()
        waitFor("OK")
        screen.onNodeWithText("Cancel").performClick()
        save()
        screen.waitUntil(5_000) { book.details.getValue(second.id).time == null }
    }

    /** On one phone, then on a new one where nothing was set up yet. */
    @Test
    fun aBackupInTheDriveIsRestoredOnANewPhone() {
        start(ReadyLayout.BASIC) { store.addSource("Bank", 123_45) }
        openSettings()
        waitFor("Connect Google Drive")
        cloudAccess.answer = false
        screen.onNodeWithText("Connect Google Drive").performScrollTo().performClick()
        waitFor("This app may not use your Google Drive. Allow it to go on.")
        assertTrue(drive.contents.isEmpty())
        cloudAccess.answer = true
        screen.onNodeWithText("Connect Google Drive").performScrollTo().performClick()
        waitFor("In the Google Drive of rani@example.com")
        waitFor("Last saved", substring = true)
        assertEquals(1, drive.contents.size)
        assertTrue(SqliteFile.isOne(drive.contents.values.single()))

        // Another account, right away and after turning it off.
        cloudAccess.chosen = "budi@example.com"
        screen.onNodeWithText("Use another account").performScrollTo().performClick()
        waitFor("In the Google Drive of budi@example.com")
        screen.waitUntil(30_000) { drive.contents.size == 1 }
        screen.onAllNodesWithText("Turn off").onLast().performScrollTo().performClick()
        waitFor("Connect Google Drive")
        cloudAccess.chosen = "rani@example.com"
        screen.onNodeWithText("Connect Google Drive").performScrollTo().performClick()
        waitFor("In the Google Drive of rani@example.com")
        // Turned on again, it never replaces what was there. Budi's isn't here.
        screen.waitUntil(30_000) { drive.contents.size == 2 }
        chip("Every month")
        waitFor("each from a month in which something changed", substring = true)
        assertEquals(RepeatEvery.MONTH, cloud.state.value.every)
        assertEquals(RepeatEvery.DAY, backup.state.value.every)
        drive.problem = BackupProblem.FULL
        runBlocking { store.addSource("Cash", 5) }
        screen.onNodeWithText("Back up now").performScrollTo().performClick()
        waitFor("Your Google Drive is full", substring = true)
        drive.problem = null

        // Everything is gone, and so is the right to use the Drive.
        drive.allowed = false
        runBlocking { store.replaceEverything(Book()) {} }
        waitFor("Get started")
        screen.onNodeWithText("Restore from Google Drive").performClick()
        waitFor("Old phone", substring = true)
        screen.onAllNodesWithText("Old phone", substring = true).assertCountEquals(2).onFirst().performClick()
        waitFor("In this file")
        screen.onNode(hasText("Import") and hasClickAction()).performScrollTo().performClick()
        waitFor("Bank")
        assertEquals(123_45, book.ledger.balance(book.ledger.sources.single().id))
    }

    /** From anywhere, also from another one of them, and Back stays in the app. */
    @Test
    fun aDestinationOpensFromOutside() {
        start(ReadyLayout.BASIC) { store.addSource("Bank", 100_000) }
        val titles = mapOf(
            Destination.HISTORY to "History", Destination.BILLS to "History", Destination.BUDGETS to "Budgets", Destination.ACCOUNTS to "Accounts",
            Destination.LOANS to "Lent and borrowed", Destination.CHARTS to "Charts", Destination.CATEGORIES to "Categories", Destination.PAYMENTS_TO_CHECK to "Payments found",
            Destination.SETTINGS to "Settings", Destination.REMINDERS to "Bill reminders", Destination.CURRENCIES to "Currencies",
            Destination.PAYMENT_NOTIFICATIONS to "Payments from notifications",
        )
        assertEquals(Destination.entries.toSet(), titles.keys)
        titles.forEach { (place, title) ->
            destination.value = place
            screen.waitUntil(30_000) { destination.value == null }
            waitFor(title)
            screen.waitForIdle()
        }
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Settings")
    }

    /** The buttons are the last of the form, and move down with what is attached. */
    private fun attach(button: String) {
        repeat(2) { scrollForm() }
        screen.onNodeWithText(button).performScrollTo().performClick()
    }

    /** Another size is another picture. */
    private var receiptSize = 300
    private fun picture() = ByteArrayOutputStream().also { createBitmap(receiptSize, 400).apply { eraseColor(android.graphics.Color.YELLOW) }.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    private fun page(): ByteArray = PdfDocument().run {
        repeat(2) { finishPage(startPage(PdfDocument.PageInfo.Builder(300, 400, it + 1).create())) }
        ByteArrayOutputStream().also { writeTo(it) }.toByteArray().also { close() }
    }

    /** A salary with its slip: added, looked at, taken away, and restored on a new phone. */
    @Test
    fun aTransactionHasPicturesAndPdfs() {
        start {
            val bank = store.addSource("Bank").id()
            store.addTransaction(Transaction(0, 100, Direction.EXPENSE, bank, today))
        }
        tab("History").performClick()
        screen.onNodeWithContentDescription("Add transaction").performClick()
        press("9")
        chip("Income")
        val photo = picture()
        val slip = page()
        picker.next = listOf(Picked("Slip.pdf") { slip.inputStream() }, Picked("Receipt.png") { photo.inputStream() })
        attach("PDF or file")
        screen.waitUntil(30_000) { screen.onAllNodesWithContentDescription("Receipt.png").fetchSemanticsNodes().isNotEmpty() }
        waitFor("These files are only on this phone.", substring = true)
        // The same once more, and something that is neither.
        attach("Picture")
        screen.waitForIdle()
        picker.next = listOf(Picked("Page.html") { "<html>".byteInputStream() })
        attach("Take a photo")
        waitFor("This file can't be read. Choose a picture or a PDF.")
        save()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 2 }
        val saved = book.details.getValue(book.ledger.transactions.last().id).attachments
        assertEquals(listOf("Slip.pdf" to true, "Receipt.png" to false), saved.map { it.name to it.isPdf })

        // Android writes a ZIP in its own way, so it has to be read back here.
        val export = File(attachmentFolder, "export.zip")
        export.outputStream().use { Archive.write(ByteArray(50_000) { i -> (i % 7).toByte() }, book, attachments, it) }
        val copies = AttachmentStore(File(attachmentFolder, "copies"))
        assertNull(runBlocking { Archive.open(export)!!.fetch(saved, copies) {} })
        assertEquals(listOf(true, true), saved.map(copies::has))

        // Seen in the list, and opened from the form.
        val id = book.ledger.transactions.last().id
        screen.waitUntil(30_000) { screen.onAllNodes(hasContentDescription("Has attachments", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        screen.onAllNodes(hasContentDescription("Has attachments", substring = true) and hasClickAction()).onFirst().performClick()
        waitFor("Edit transaction")
        repeat(2) { scrollForm() }
        screen.onNodeWithContentDescription("Slip.pdf").performScrollTo().performClick()
        screen.waitUntil(30_000) { screen.onAllNodesWithContentDescription("Page 1 of 2").fetchSemanticsNodes().isNotEmpty() }
        enlarge("Page 1 of 2")
        screen.onNodeWithContentDescription("Close").performClick()
        repeat(2) { scrollForm() }
        screen.onNodeWithContentDescription("Receipt.png").performScrollTo().performClick()
        screen.waitUntil(30_000) { screen.onAllNodesWithContentDescription("Share").fetchSemanticsNodes().isNotEmpty() }
        screen.waitUntil(30_000) { screen.onAllNodesWithContentDescription("Receipt.png").fetchSemanticsNodes().size == 2 }
        enlarge("Receipt.png")

        // In the Drive, each is a file of its own.
        runBlocking {
            drive.allowed = true
            cloud.turnOn("rani@example.com")
            cloud.save(Backup.content(book, null, emptyList(), InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, attachments), today)
        }
        assertEquals(saved.map { it.key }.toSet(), drive.files.keys)
        screen.onAllNodesWithContentDescription("Delete").onLast().performClick()
        screen.waitUntil(30_000) { screen.onAllNodesWithContentDescription("Receipt.png").fetchSemanticsNodes().isEmpty() }
        screen.onNodeWithText("These files are only on this phone.", substring = true).assertDoesNotExist()
        save()
        screen.waitUntil(30_000) { book.details.getValue(id).attachments.size == 1 }

        // A new phone, where one of them can't be found at first.
        attachments.delete(saved.map { it.hash }.toSet())
        drive.files -= saved[1].key
        runBlocking { store.replaceEverything(Book()) {} }
        waitFor("Get started")
        screen.onNodeWithText("Restore from Google Drive").performClick()
        waitFor("Old phone", substring = true)
        screen.onNodeWithText("Old phone", substring = true).performClick()
        waitFor("1 of 2 are missing, and would be left out.")
        // A damaged one doesn't count, and nothing is replaced until the user knows.
        documents.inFolder = mapOf(saved[1] to ByteArray(9))
        screen.onNodeWithText("Choose the folder of the backup").performScrollTo().performClick()
        waitFor("All of them are there and are restored, too.")
        screen.onNode(hasText("Import") and hasClickAction()).performScrollTo().performClick()
        waitFor("They couldn't be fetched. Nothing has changed.", substring = true)
        waitFor("1 of 2 are missing, and would be left out.")
        assertEquals(null, book.settings)
        documents.inFolder = mapOf(saved[1] to attachmentOf(photo))
        screen.onNodeWithText("Choose the folder of the backup").performScrollTo().performClick()
        waitFor("All of them are there and are restored, too.")
        screen.onNode(hasText("Import") and hasClickAction()).performScrollTo().performClick()
        screen.waitUntil(30_000) { store.book.value?.ledger?.transactions?.size == 2 }
        assertEquals(saved, book.details.getValue(id).attachments)
        assertEquals(listOf(true, true), saved.map(attachments::has))
    }

    /** With two fingers, then moved with one, and made small again. */
    private fun enlarge(name: String) {
        // The one in the form is still there, below.
        val shown = screen.onAllNodesWithContentDescription(name).onLast()
        fun left() = shown.fetchSemanticsNode().positionInRoot.x
        val before = left()
        shown.performTouchInput { pinch(center - Offset(40f, 0f), center - Offset(160f, 0f), center + Offset(40f, 0f), center + Offset(160f, 0f)) }
        screen.waitForIdle()
        val large = left()
        assertTrue("$before, then $large", large < before - 50)
        shown.performTouchInput { swipe(center, center + Offset(5_000f, 0f)) }
        screen.waitForIdle()
        // As far as its edge, and no further.
        assertEquals(before, left(), 2f)
        shown.performTouchInput { pinch(center - Offset(160f, 0f), center - Offset(20f, 0f), center + Offset(160f, 0f), center + Offset(20f, 0f)) }
        screen.waitForIdle()
        assertEquals(before, left(), 2f)
    }

    /** What the app made of it. */
    /** Filled in from a photo, corrected with a tap, and with one that was recorded before. */
    @Test
    fun aReceiptFillsInTheForm() {
        start {
            store.addSource("Cash", 100_000)
            store.addSource("Visa", 100_000)
            store.addCategory("Groceries")
        }
        tab("History").performClick()
        fun take(vararg rows: String) {
            screen.onNodeWithContentDescription("Add transaction").performClick()
            receiptReader.rows = rows.toList()
            picker.next = listOf(Picked("Receipt.png") { picture().inputStream() })
            screen.onNodeWithContentDescription("From a receipt").performClick()
            // In the menu, and not the chip for attachments below.
            screen.onNode(hasText("Take a photo") and !isSelectable()).performClick()
        }
        take("CORNER MARKET", "01/02/2027 6:41 PM", "MILK 4.29", "TOTAL $10.61", "VISA $10.61")
        waitFor("Read on this phone. Check the amount.")
        save()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 1 }
        val first = book.ledger.transactions.single()
        assertEquals(listOf(1061L, LocalDate.of(2027, 1, 2), "Visa", "Groceries"), listOf(first.amount, first.date, book.sourceNames[first.sourceId], book.categoryNames[first.categoryId]))
        book.details.getValue(first.id).run { assertEquals(listOf("Corner Market", "18:41", 1), listOf(notes, time.toString(), attachments.size)) }

        // The same receipt again.
        take("CORNER MARKET", "01/02/2027 6:41 PM", "TOTAL $10.61")
        waitFor("This receipt is already there")
        pressBack()

        // A payment that was recorded without its receipt. The amount is found with a tap on another one.
        runBlocking { store.addTransaction(Transaction(0, 2500, Direction.EXPENSE, first.sourceId, LocalDate.of(2027, 1, 2)), Details(notes = "Lunch")) }
        receiptSize = 310
        take("WARUNG", "01/02/2027", "Nasi 25.00", "Parkir 99.00")
        waitFor("Or was it one of these?")
        chip("$25.00")
        waitFor("Recorded already?")
        screen.onNodeWithText("Add the receipt to it").performScrollTo().performClick()
        screen.waitUntil(30_000) { book.details.values.count { it.attachments.isNotEmpty() } == 2 }
        assertEquals(2, book.ledger.transactions.size)
        assertEquals("Lunch", book.details.values.single { it.attachments.isNotEmpty() && it.notes != "Corner Market" }.notes)
        // The form closes. If the test ended before that, its clock would stop in the middle, and its cleanup would wait forever.
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Add the receipt to it").fetchSemanticsNodes().isEmpty() }
        screen.waitForIdle()
    }

    /** Without the form: read, corrected in words, and added to a payment that is there already. */
    @Test
    fun aReceiptIsAddedInTheQuickEntry() {
        start {
            store.addSource("Cash", 100_000)
            store.addSource("Visa", 100_000)
            store.addCategory("Groceries")
        }
        fun take(vararg rows: String) {
            screen.onNodeWithContentDescription("Add transaction").performTouchInput { longClick() }
            waitFor(BOX)
            receiptReader.rows = rows.toList()
            picker.next = listOf(Picked("Receipt.png") { picture().inputStream() })
            screen.onNodeWithContentDescription("From a receipt").performClick()
            screen.onNodeWithText("Picture").performClick()
        }
        fun write(text: String) {
            screen.onNodeWithText(CORRECTION).performTextInput(text)
            screen.onNodeWithContentDescription("Send").performClick()
        }
        tab("History").performClick()
        take("CORNER MARKET", "01/02/2027 6:41 PM", "MILK 4.29", "TOTAL $10.61", "VISA $10.61")
        waitFor("Read on this phone. Check the amount.")
        screen.onNodeWithText("Groceries").assertExists()
        write("no, 12 from cash")
        waitFor("$12.00")
        write("split by 4")
        waitFor("I can't work that out here. Write the amount, such as 45k.")
        assertEquals(emptyList<Transaction>(), book.ledger.transactions)
        screen.onNodeWithText("Add").performClick()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 1 }
        val first = book.ledger.transactions.single()
        assertEquals(listOf(1200L, LocalDate.of(2027, 1, 2), "Cash", "Groceries"), listOf(first.amount, first.date, book.sourceNames[first.sourceId], book.categoryNames[first.categoryId]))
        book.details.getValue(first.id).run { assertEquals(listOf("Corner Market", 1), listOf(notes, attachments.size)) }

        // One that was recorded without its receipt.
        runBlocking { store.addTransaction(Transaction(0, 2500, Direction.EXPENSE, first.sourceId, LocalDate.of(2027, 1, 2)), Details(notes = "Lunch")) }
        receiptSize = 310
        take("WARUNG", "01/02/2027", "TOTAL 25.00")
        waitFor("Recorded already?")
        screen.onNodeWithText("Add the receipt to it").performScrollTo().performClick()
        screen.waitUntil(30_000) { book.details.values.count { it.attachments.isNotEmpty() } == 2 }
        assertEquals(2, book.ledger.transactions.size)

        // The rest is in the form, where the receipt isn't read again.
        receiptSize = 320
        take("KIOSK", "01/02/2027", "TOTAL 7.00")
        waitFor("$7.00")
        receiptReader.rows = listOf("TOTAL 99.00")
        screen.onNodeWithText("All fields").performClick()
        waitFor("Save")
        save()
        screen.waitUntil(30_000) { book.ledger.transactions.size == 3 }
        assertEquals(700L to 1, book.ledger.transactions.last().let { it.amount to book.details.getValue(it.id).attachments.size })
        // See the test above.
        screen.waitUntil(30_000) { screen.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty() }
        screen.waitForIdle()
    }

    private fun attachmentOf(picture: ByteArray): ByteArray {
        val other = AttachmentStore(File(attachmentFolder, "other"))
        val taken = AttachmentIntake(other, attachmentFolder).take("Receipt.png") { picture.inputStream() } as Taken.Done
        return other.read(taken.attachment)!!
    }

    /** Found next to the bills, and only on once Android allows it. */
    @Test
    fun remindersAreTurnedOnNextToTheBills() {
        start(ReadyLayout.BILLS) {
            val bank = store.addSource("Bank", 100_000).id()
            store.addTransaction(Transaction(0, 900, Direction.EXPENSE, bank, today, Kind.UPCOMING, dueDate = LocalDate.now().plusDays(20), paid = false))
        }
        open("Remind me of bills")
        waitFor("Nothing leaves the phone for this.", substring = true)
        reminderAccess.answer = false
        screen.onNode(isToggleable()).performClick()
        waitFor("Android blocks the notifications")
        assertEquals(false, reminders.settings.value.on)
        reminderAccess.answer = true
        screen.onNode(isToggleable()).performClick()
        waitFor("9:00 AM")
        screen.onNodeWithText("Android blocks the notifications").assertDoesNotExist()
        assertEquals(LocalDate.now().plusDays(19).atTime(9, 0), alarm)
        screen.onNodeWithText("3 days before").performClick()
        screen.onNodeWithText("6:00 PM").performScrollTo().performClick()
        screen.waitForIdle()
        assertEquals(LocalDate.now().plusDays(17).atTime(18, 0), alarm)
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("To pay")
        // There is nothing to offer any more.
        screen.onNodeWithText("Remind me of bills").assertDoesNotExist()
    }

    @Test
    fun theLegalTextsAreInTheSettings() {
        start(ReadyLayout.BASIC)
        openSettings()
        screen.onNodeWithText("About and legal").performScrollTo().performClick()
        waitFor("Your records stay on this phone.", substring = true)
        screen.onNodeWithText("IBM Plex Sans").performScrollTo().performClick()
        waitFor("SIL OPEN FONT LICENSE", substring = true)
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Open source licenses")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Your data")
    }

    @Test
    fun aBackupThatFailsIsShownUntilItIsTurnedOff() {
        start(ReadyLayout.BASIC)
        openSettings()
        screen.onNodeWithText("Choose a folder").performScrollTo().performClick()
        waitFor("In the folder Documents/Money")
        runBlocking { backup.save(BackupContent("anything") { ByteArray(1) }, today) }
        waitFor("The backup can't be saved in this folder any more. Choose it again, or another one.")
        repeat(2) { screen.onNodeWithContentDescription("Back").performClick() }
        screen.onNodeWithText("The automatic backup doesn't work any more").assertIsDisplayed()
        screen.onNodeWithText("Check").performClick()
        screen.onNodeWithText("Turn off").performScrollTo().performClick()
        waitFor("Choose a folder")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Spent this month")
        screen.onNodeWithText("The automatic backup doesn't work any more").assertDoesNotExist()
    }

    @Test
    fun aPaymentFromANotificationIsCheckedAndSaved() {
        start(ReadyLayout.BASIC) { store.addSource("Card") }
        openSettings()
        screen.onNodeWithText("Set up").performScrollTo().performClick()
        waitFor("Android has to allow it first")
        repeat(3) { screen.onNodeWithContentDescription("Back").performClick() }
        access.allowed = true
        openSettings()
        screen.onNodeWithText("Set up").performScrollTo().performClick()
        waitFor("Chatter")
        screen.onNodeWithText("My Bank").performClick()
        repeat(3) { screen.onNodeWithContentDescription("Back").performClick() }
        runBlocking {
            payments.received("bank", "My Bank", "You paid \$12.50 at Blue Bottle", today, 0)
            payments.received("bank", "My Bank", "You paid \$3.00 at Kiosk", today, 1)
            payments.received("chat", "Chatter", "I paid \$5.00 at Kiosk", today, 2)
        }
        waitFor("2 payments to check")
        screen.onNodeWithText("Check").performClick()
        waitFor("My Bank: You paid \$12.50 at Blue Bottle")
        screen.onAllNodesWithText("Dismiss").onFirst().performScrollTo().performClick()
        screen.waitUntil(30_000) { payments.found.value.size == 1 }
        screen.onNodeWithText("Save").performScrollTo().performClick()
        waitFor("Nothing is waiting.")
        val saved = book.ledger.transactions.single()
        assertEquals(1250, saved.amount)
        assertEquals("Blue Bottle", book.details.getValue(saved.id).notes)
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Spent this month")
        screen.onNodeWithText("Check").assertDoesNotExist()
    }

    @Test
    fun aFileFromAnotherAppReplacesEverythingAfterAWarning() {
        start(ReadyLayout.BASIC) {
            val bank = store.addSource("Old bank").id()
            store.addTransaction(Transaction(0, 100, Direction.EXPENSE, bank, today))
        }
        documents.toOpen = "Date,Amount,Account,Category,Budget,Paid\n03/04/2026,-5.00,Wallet,Food,Life,yes\n" +
            "05/06/2026,20.00,Wallet,Salary,,yes\nsomeday,1.00,Wallet,Food,,yes\n07/08/2026,-7.00,Wallet,Food,Life,no"
        openSettings()
        screen.onNodeWithText("Import a file").performScrollTo().performClick()
        waitFor("Which date is right?")
        screen.onNodeWithText("Next").performScrollTo().assertIsNotEnabled()
        choose("Which date is right?", "03/04/2026 → Apr 3, 2026")
        amount("Life, limit each month", "300")
        screen.onNodeWithText("Next").performScrollTo().performClick()
        waitFor("1 line is left out")
        // Going back keeps the answers.
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Which date is right?")
        screen.onNodeWithText("03/04/2026 → Apr 3, 2026").assertExists()
        screen.onNodeWithText("Next").performScrollTo().performClick()
        waitFor("1 line is left out")
        screen.onNodeWithText("Line 4: no readable date").assertExists()
        assertEquals(listOf("Old bank"), book.sourceNames.values.toList())
        screen.onNodeWithText("Export it first").performScrollTo().performClick()
        assertTrue("Old bank" in documents.saved!!.second)
        screen.onNodeWithText("Delete and replace").performScrollTo().performClick()
        waitFor("Spent this month")
        assertEquals(listOf("Wallet"), book.sourceNames.values.toList())
        assertEquals(listOf("2026-04-03", "2026-06-05", "2026-08-07"), book.ledger.transactions.map { it.date.toString() })
        assertEquals(listOf(true, true, false), book.ledger.transactions.map { it.paid })
        assertEquals(30_000L, book.ledger.budgets.single().limit)
        // Every expense is in it, so it goes on counting everything by itself.
        assertEquals(CategoryRule.Every, book.ledger.budgets.single().rule)
    }

    /** The backup of another app says more than its CSV, so there is nothing to match. */
    @Test
    fun theBackupOfAnotherAppIsImportedAsItIs() {
        start(ReadyLayout.BASIC) { store.addSource("Old bank") }
        val folder = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("other", ".sql", folder).also { it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            listOf(
                "CREATE TABLE wallets (wallet_pk TEXT, name TEXT, \"order\" INTEGER, currency TEXT, decimals INTEGER)",
                "CREATE TABLE categories (category_pk TEXT, name TEXT, main_category_pk TEXT)",
                "CREATE TABLE transactions (transaction_pk TEXT, paired_transaction_fk TEXT, name TEXT, amount REAL, note TEXT, category_fk TEXT, wallet_fk TEXT, " +
                    "date_created INTEGER, income INTEGER, paid INTEGER, skip_paid INTEGER)",
                "INSERT INTO wallets VALUES ('0', 'Jago', 0, 'idr', 2), ('1', 'Cash', 1, 'idr', 2)",
                "INSERT INTO categories VALUES ('0', 'Balance Correction', NULL), ('1', 'Food', NULL), ('2', 'Coffee', '1')",
                "INSERT INTO transactions VALUES ('a', NULL, '', 1000000.0, '', '0', '0', 1797000000, 1, 1, 0), " +
                    "('b', NULL, 'Lunch', -25000.5, '', '1', '0', 1797100000, 0, 1, 0), " +
                    "('c', NULL, '', 200000.0, '', '0', '1', 1797200001, 1, 1, 0), ('d', 'c', '', -200000.0, '', '0', '0', 1797200000, 0, 1, 0), " +
                    "('e', NULL, 'Gym', -9000.0, '', '1', '0', 1797300000, 0, 0, 1)",
            ).forEach(database::execSQL)
        }
        documents.bytes = file.readBytes()
        file.delete()
        openSettings()
        screen.onNodeWithText("Import a file").performScrollTo().performClick()
        waitFor("The same as in the app it comes from.")
        assertEquals(listOf("Old bank"), book.sourceNames.values.toList())
        screen.onNodeWithText("Delete and replace").performScrollTo().performClick()
        waitFor("Spent this month")
        assertEquals(listOf(77_499_950L, 20_000_000L), book.ledger.sources.map { book.ledger.balance(it.id) })
        // The payment that was skipped there is skipped here, too.
        assertEquals("Gym", book.details.values.single { it.skipped }.notes)
        assertTrue(book.openBills.isEmpty())
        assertEquals("IDR", book.settings!!.currency)
        // The layout stays as it was.
        assertEquals(spec(ReadyLayout.BASIC), interfaces.saved.value!!.spec)
    }

    @Test
    fun anExportIsRestoredOnANewPhone() {
        val card = """{"version":1,"tabs":[{"screen":"home","icon":"home"},{"screen":"add","icon":"wallet"}],"screens":[
            {"id":"home","title":"Mine","form":null,"components":[{"id":"n","type":"net_worth_card"}]},
            {"id":"add","title":"Add","form":{"entity":"transaction"},"components":[{"id":"a","type":"amount_field"},{"id":"s","type":"source_field"}]}]}"""
        documents.toOpen = Csv.write(
            listOf(
                listOf("record", "id", "name", "amount", "decimals", "count_loans", "notes"),
                listOf("settings", "1", "USD", "", "2", "false", """{"shake":"on","reminders":"on"}"""),
                listOf("layout", "", "", "", "", "", card),
                listOf("source", "4", "Bank", "12.50", "", "", ""),
            ),
        )
        start(layout = null)
        screen.onNodeWithText("Restore from a file").performClick()
        waitFor("In this file")
        // What needs a permission can't come along.
        screen.onNodeWithText("Turn these on yourself afterwards", substring = true).assertTextContains("Bill reminders", substring = true)
        screen.onNode(hasText("Import") and hasClickAction()).performScrollTo().performClick()
        // So it leads to where they are.
        waitFor("Language")
        assertEquals(listOf(true, false), listOf(quickEntry.state.value.shake, reminders.settings.value.on))
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("$12.50")
        assertEquals(setOf(4L), book.sourceNames.keys)
        screen.onNode(hasContentDescription("Mine") and isSelectable()).assertIsDisplayed()
    }
}

private class FakeAccess : PaymentAccess {
    var allowed = false
    override fun isAllowed(context: Context) = allowed
    override fun openSettings(context: Context) = Unit
    override fun apps(context: Context) = listOf(InstalledApp("bank", "My Bank"), InstalledApp("chat", "Chatter"))
}

/** A phone that can have the model, but doesn't yet. */
private class FakeNano : NanoModel {
    val used = mutableListOf<String>()
    var answer: NanoAnswer = NanoAnswer.Text("[]")
    private var isThere = false
    override val isLikely = true
    override suspend fun status() = (if (isThere) NanoStatus.READY else NanoStatus.DOWNLOADABLE).also { used += "status" }
    override fun download() = flow {
        emit(700L)
        isThere = true
    }
    override suspend fun ask(prompt: String) = answer.also { used += prompt }
}

/**
 * The test clock runs all frames of an animation without a break. On a slow emulator that can block the app for longer
 * than Android allows. A few frames are enough to have both screens of a transition at the same time.
 */
private object ShortAnimations : MotionDurationScale {
    override val scaleFactor = 0.2f
}

/** A folder that is always gone. */
private const val BOX = "Write or say a transaction"
private const val CORRECTION = "Wrong? Write what: no, 50k"
private const val LINE = "Or write it: lunch 45k from cash"

private object NoFolder : BackupFolder {
    override suspend fun create(folder: String, name: String, bytes: ByteArray) = Written.Failed(BackupProblem.GONE)
    override suspend fun write(file: String, bytes: ByteArray) = Written.Failed(BackupProblem.GONE)
    override suspend fun delete(file: String) = Unit
    override fun nameOf(folder: String) = folder
    override fun release(folder: String) = Unit
}

/** A Drive that belongs to the user once they allowed it. */
private class FakeDrive : Drive {
    var allowed = false
    var problem: BackupProblem? = null
    /** Each account has a Drive of its own. */
    private val drives = mutableMapOf<String?, LinkedHashMap<String, ByteArray>>()
    private var made = 0
    val contents get() = drives.getOrPut(owner) { linkedMapOf() }

    private fun <T> answer(value: () -> T): Answer<T> = (problem ?: BackupProblem.NOT_ALLOWED.takeIf { !allowed })?.let { Answer.Bad(it) } ?: Answer.Good(value())
    private fun keep(file: String, bytes: ByteArray) = when (val answer = answer { file }) {
        is Answer.Bad -> Written.Failed(answer.why)
        is Answer.Good -> Written.Done(file).also { contents[file] = bytes }
    }

    override var owner: String? = null
    /** The token of the fake is the address. */
    override suspend fun account(token: String?) = answer { token ?: owner!! }
    /** By [Attachment.key]. */
    val files = mutableMapOf<String, ByteArray>()
    override suspend fun createAttachment(folder: String, attachment: Attachment, bytes: ByteArray) = when (val answer = answer { attachment.key }) {
        is Answer.Bad -> Written.Failed(answer.why)
        is Answer.Good -> Written.Done(attachment.key).also { files[attachment.key] = bytes }
    }
    override val attachments = object : AttachmentSource {
        override suspend fun find(wanted: List<Attachment>) = answer { wanted.filter { it.key in files }.map { it.hash }.toSet() }
        override suspend fun read(attachment: Attachment) = answer { files.getValue(attachment.key) }
    }
    override suspend fun files() = answer { contents.map { (id, bytes) -> DriveFile(id, "Old phone", Instant.parse("2026-12-20T10:15:00Z"), bytes.size.toLong()) } }
    override suspend fun read(file: String) = answer { contents.getValue(file) }
    override suspend fun create(folder: String, name: String, bytes: ByteArray) = keep("file${made++}", bytes)
    override suspend fun write(file: String, bytes: ByteArray) = keep(file, bytes)
    override suspend fun delete(file: String) {
        contents -= file
    }
    override fun nameOf(folder: String) = folder
    override fun release(folder: String) = Unit
}

private class FakeCloudAccess(private val drive: FakeDrive) : CloudAccess {
    /** What the user answers when Google asks. */
    var answer = true
    /** The account they choose then. */
    var chosen = "rani@example.com"
    override fun isAvailable(context: Context) = true

    @Composable
    override fun asker(onAnswer: (Answer<String?>) -> Unit) = { account: String? ->
        drive.allowed = answer
        onAnswer(if (answer) Answer.Good(account ?: chosen) else Answer.Bad(BackupProblem.NOT_ALLOWED))
    }
}

/** Opens [toOpen] and keeps what is saved. */
private class FakeDocuments : Documents {
    var toOpen = ""
    var bytes: ByteArray? = null
    var saved: Pair<String, String>? = null

    @Composable
    override fun opener(onRead: (OpenedFile) -> Unit) = { onRead(OpenedFile(bytes ?: toOpen.toByteArray())) }

    @Composable
    override fun largeSaver(type: String, write: (OutputStream) -> Unit, onSaved: (Boolean) -> Unit): (String) -> Unit = {
        saved = it to Csv.decode(ByteArrayOutputStream().also(write).toByteArray())
        onSaved(true)
    }

    /** What is in the folder the user chooses. */
    var inFolder = emptyMap<Attachment, ByteArray>()

    @Composable
    override fun attachments(onChosen: (AttachmentSource) -> Unit) = {
        onChosen(object : AttachmentSource {
            override suspend fun find(wanted: List<Attachment>) = Answer.Good(inFolder.keys.intersect(wanted.toSet()).map { it.hash }.toSet())
            override suspend fun read(attachment: Attachment) = Answer.Good(inFolder.getValue(attachment))
        })
    }

    @Composable
    override fun folder(onChosen: (String) -> Unit) = { onChosen("Documents/Money") }
}

/** Always gives [next], whatever is tapped. */
private class FakeTextReader : TextReader {
    var rows = listOf<String>()
    override suspend fun prepare(onDownload: () -> Unit) = ReaderState.READY
    override suspend fun read(picture: Bitmap) = rows.mapIndexed { i, row -> Piece(row, 100f, 40f * i, 200f, 20f) }
}

private class FakePicker : AttachmentPicker {
    var next = listOf<Picked>()
    @Composable override fun camera(onPicked: (List<Picked>) -> Unit) = { onPicked(next) }
    @Composable override fun pictures(one: Boolean, onPicked: (List<Picked>) -> Unit) = { onPicked(next) }
    @Composable override fun files(one: Boolean, onPicked: (List<Picked>) -> Unit) = { onPicked(next) }
}

private class FakeVault : KeyVault {
    private var key: String? = null
    override val hasKey = MutableStateFlow(false)
    override val setup = MutableStateFlow(AiSetup())
    override suspend fun read() = key?.let { AiConnection(it, setup.value) }
    override suspend fun save(key: String, setup: AiSetup) {
        this.key = key
        this.setup.value = setup
        hasKey.value = true
    }
    override suspend fun useModel(model: String) {
        setup.value = setup.value.copy(model = model)
    }
    override suspend fun remove() {
        key = null
        hasKey.value = false
    }
}

private class FakeReminderAccess : ReminderAccess {
    /** What the user answers when Android asks. */
    var answer = true
    private var allowed = false
    override fun isAllowed(context: Context) = allowed

    @Composable
    override fun asker(onAnswer: (Boolean) -> Unit) = {
        allowed = answer
        onAnswer(answer)
    }
    override fun openSettings(context: Context) = Unit
}
