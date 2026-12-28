package dev.djabari.growingexpensetracker.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.lock.PhoneLock
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.form.QuickEntry
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LockScreenTest {
    @get:Rule
    val screen = createComposeRule()

    private val stored = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_lock", Context.MODE_PRIVATE).apply { edit().clear().commit() }
    private var time = 0L
    private var isOwner = true
    private var hasPin = true
    private var asked = 0
    private val phone = object : PhoneLock {
        override fun isSecure() = hasPin
        override suspend fun ask(activity: ComponentActivity): Boolean {
            asked++
            return isOwner
        }
    }

    private fun isGone(text: String) = screen.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()

    @Test
    fun nothingIsThereWhileItIsLocked() {
        val lock = AppLock(stored, phone) { time }.apply { turn(true) }
        screen.setContent {
            ExpenseTrackerTheme {
                LockGate(lock) {
                    var count by rememberSaveable { mutableIntStateOf(0) }
                    Column {
                        Text("Balance $count")
                        Button({ count++ }) { Text("More") }
                    }
                }
            }
        }
        screen.onNodeWithText("More").performClick()
        screen.onNodeWithText("Balance 1").assertIsDisplayed()
        isOwner = false
        lock.left()
        time += AppLock.STAYS_OPEN
        lock.entered()
        screen.onNodeWithText("Expense Tracker is locked").assertIsDisplayed()
        assertEquals(true, isGone("Balance"))
        // It asked once by itself, and not again after the no.
        assertEquals(1, asked)
        screen.onNodeWithText("Unlock").performClick()
        screen.waitForIdle()
        assertEquals(2, asked)
        assertEquals(true, isGone("Balance"))
        isOwner = true
        screen.onNodeWithText("Unlock").performClick()
        // What was entered is still there.
        screen.onNodeWithText("Balance 1").assertIsDisplayed()
    }

    /** The list of recent apps shows the app itself at first, not a picture of it. */
    @Test
    fun itIsCoveredWhenItIsNotInFront() {
        val lock = AppLock(stored, phone) { time }
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        screen.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        screen.setContent { CompositionLocalProvider(LocalLifecycleOwner provides owner) { ExpenseTrackerTheme { LockGate(lock) { Text("Balance") } } } }
        fun move(to: Lifecycle.State) {
            screen.runOnUiThread { owner.lifecycle.currentState = to }
            screen.waitForIdle()
        }
        move(Lifecycle.State.STARTED)
        screen.onNodeWithTag(COVER).assertDoesNotExist()
        lock.turn(true)
        screen.onNodeWithTag(COVER).assertIsDisplayed()
        move(Lifecycle.State.RESUMED)
        screen.onNodeWithTag(COVER).assertDoesNotExist()
        screen.onNodeWithText("Balance").assertIsDisplayed()
    }

    @Test
    fun onlyTheOwnerTurnsItOnAndOff() {
        val lock = AppLock(stored, phone) { time }
        screen.setContent { ExpenseTrackerTheme { LockPanel(lock) } }
        fun tap() = screen.onNode(isToggleable()).performClick()
        hasPin = false
        tap()
        screen.onNodeWithText("Your phone has no screen lock yet", substring = true).assertIsDisplayed()
        assertEquals(0, asked)
        hasPin = true
        isOwner = false
        tap()
        screen.onNode(isToggleable()).assertIsOff()
        isOwner = true
        tap()
        screen.onNode(isToggleable()).assertIsOn()
        assertEquals(true, isGone("Your phone has no screen lock yet"))
        isOwner = false
        tap()
        screen.onNode(isToggleable()).assertIsOn()
        assertEquals(true, AppLock(stored, phone) { time }.isLocked.value)
    }

    @Test
    fun theQuickEntryRecordsWithoutShowingWhatIsThere() {
        val database = Room.inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>()).setDriver(AndroidSQLiteDriver()).build()
        val store = LedgerStore(database)
        val today = LocalDate.of(2027, 1, 3)
        runBlocking {
            store.load()
            store.chooseCurrency("USD", 2)
            val secret = store.addSource("Secret bank", 100_000)
            val gifts = store.addCategory("Gifts")
            check(secret is SaveResult.Saved && gifts is SaveResult.Saved)
            // The same words as before, so it knows the category.
            store.addTransaction(Transaction(0, 900, Direction.EXPENSE, secret.id, today, categoryId = gifts.id), Details("flowers"))
        }
        screen.setContent {
            val book by store.book.collectAsState()
            ExpenseTrackerTheme { QuickEntry(book!!, Money.of(book!!), store, today, TransactionDraft.startingWith(book!!, today), onAll = {}, onDismiss = {}, hidden = true) }
        }
        screen.onNode(hasSetTextAction()).performTextInput("flowers 12")
        screen.onNodeWithContentDescription("Send").performClick()
        screen.onNodeWithText("The app is locked", substring = true).assertIsDisplayed()
        listOf("Secret", "Gifts", "1,000", "900").forEach { assertEquals(it, true, isGone(it)) }
        screen.onNodeWithText("Add").performClick()
        screen.waitUntil(30_000) { store.book.value!!.ledger.transactions.size == 2 }
        val added = store.book.value!!.ledger.transactions.last()
        assertEquals(listOf(1_200L, "Secret bank", "Gifts"), listOf(added.amount, store.book.value!!.sourceNames[added.sourceId], store.book.value!!.categoryNames[added.categoryId]))
        database.close()
    }
}
