package com.farhanfdjabari.growingexpensetracker.ui

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import com.farhanfdjabari.growingexpensetracker.data.AppDatabase
import com.farhanfdjabari.growingexpensetracker.data.Details
import com.farhanfdjabari.growingexpensetracker.data.LedgerStore
import com.farhanfdjabari.growingexpensetracker.data.Repeat
import com.farhanfdjabari.growingexpensetracker.data.RepeatEvery
import com.farhanfdjabari.growingexpensetracker.data.SaveResult
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * Uses the app the way a person would. Runs on an emulator set to English, because Robolectric never
 * becomes idle while a dialog with a text field is open.
 */
class ExpenseTrackerScreenTest {
    @get:Rule
    val screen = createComposeRule()

    private val today = LocalDate.of(2027, 1, 3)
    private val database = Room
        .inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val store = LedgerStore(database)
    private val book get() = store.book.value!!

    @After
    fun close() = database.close()

    private fun start(prepare: suspend () -> Unit = { store.chooseCurrency("USD", 2) }) {
        runBlocking {
            store.load()
            prepare()
        }
        screen.setContent {
            val book by store.book.collectAsState()
            ExpenseTracker(book!!, store, today)
        }
    }

    private fun SaveResult.id() = (this as SaveResult.Saved).id

    private fun waitFor(text: String) = screen.waitUntil(30_000) {
        screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    /** Taps something on a screen made of components, scrolling to it first. */
    private fun open(text: String) {
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text) and hasClickAction())
        screen.onNode(hasText(text) and hasClickAction()).performClick()
    }

    private fun type(field: String, text: String) =
        screen.onNode(hasSetTextAction() and hasText(field)).performScrollTo().performTextInput(text)

    private fun choose(field: String, option: String) {
        screen.onNodeWithText(field).performScrollTo().performClick()
        screen.onAllNodesWithText(option).onLast().performScrollTo().performClick()
    }

    private fun addNew(field: String, option: String, name: String) {
        choose(field, option)
        screen.onNode(hasSetTextAction() and hasText("Name")).performTextInput(name)
        screen.onNodeWithText("Add").performClick()
        waitFor(name)
    }

    private fun save() = screen.onNodeWithText("Save").performScrollTo().performClick()

    @Test
    fun currencyIsChosenBeforeAnythingElse() {
        start(prepare = {})
        screen.onNode(hasSetTextAction()).performTextInput("yen")
        screen.onNodeWithText("Japanese Yen").performClick()
        screen.onNodeWithText("You can't change it later", substring = true).assertIsDisplayed()
        assertNull(book.settings)
        screen.onNodeWithText("Use").performClick()
        waitFor("Net worth")
        screen.onNode(hasText("Income") and hasText("¥0")).assertIsDisplayed()
    }

    @Test
    fun firstExpenseWithNewSourceAndCategory() {
        start()
        open("Add expense")
        save()
        screen.onNodeWithText("Enter an amount above zero", substring = true).assertIsDisplayed()
        screen.onNodeWithText("Choose a source").assertIsDisplayed()

        type("Amount", "12.50")
        addNew("Category", "New category", "Food")
        addNew("Source", "New source", "Bank")
        save()

        waitFor("Net worth")
        screen.onNode(hasText("Expenses") and hasText("$12.50")).assertIsDisplayed()
        screen.onNode(hasText("Bank") and hasText("-$12.50")).assertIsDisplayed()
        assertEquals("Food", book.categoryNames[book.ledger.transactions.single().categoryId])
    }

    @Test
    fun loanIsRepaidButNotBeyondItsAmount() {
        start {
            store.chooseCurrency("USD", 2)
            val bank = store.addSource("Bank").id()
            store.addTransaction(Transaction(0, 5_000, Direction.EXPENSE, bank, today, Kind.LENT), Details(person = "Sam"))
        }
        open("Add transaction")
        type("Amount", "60")
        choose("Kind", "Repayment")
        choose("Loan being repaid", "Lent: Sam")
        save()
        waitFor("Repayments can't add up to more than the loan")
        assertEquals(1, book.ledger.transactions.size)

        screen.onNode(hasSetTextAction() and hasText("Amount")).performScrollTo().performTextReplacement("50")
        save()
        waitFor("Net worth")
        assertEquals(Direction.INCOME, book.ledger.transactions.last().direction)
        assertEquals(0, book.ledger.outstanding(book.ledger.transactions.first().id))
    }

    @Test
    fun deletingACategoryMovesItsTransactions() {
        start {
            store.chooseCurrency("USD", 2)
            val bank = store.addSource("Bank").id()
            val food = store.addCategory("Food").id()
            repeat(2) { store.addTransaction(Transaction(0, 100, Direction.EXPENSE, bank, today, categoryId = food)) }
        }
        open("Set up")
        open("Food")
        screen.onNodeWithText("Delete").performClick()
        screen.onNodeWithText("2 transactions will become Uncategorized", substring = true).assertIsDisplayed()
        screen.onAllNodesWithText("Delete").onLast().performClick()
        waitFor("Categories")
        assertEquals(listOf(null, null), book.ledger.transactions.map { it.categoryId })
    }

    @Test
    fun deletingTheNewestRepeatCanKeepTheSeries() {
        start {
            store.chooseCurrency("USD", 2)
            val bank = store.addSource("Bank").id()
            val start = today.minusDays(7)
            store.addTransaction(
                Transaction(0, 900, Direction.INCOME, bank, start, Kind.REPEATING),
                Details(repeat = Repeat.startingOn(start, RepeatEvery.WEEK)),
            )
            store.addDueRepeats(today)
        }
        open("All transactions")
        screen.onNode(hasText("Jan 3, 2027 · Bank")).performClick()
        waitFor("Edit transaction")
        screen.onNodeWithText("Delete").performClick()
        screen.onNodeWithText("Delete, keep repeating").performClick()
        screen.waitUntil(30_000) {
            screen.onAllNodesWithText("Edit transaction").fetchSemanticsNodes().isEmpty()
        }
        val left = book.ledger.transactions.single()
        assertEquals(today.plusDays(7), book.details.getValue(left.id).repeat!!.next)
    }
}
