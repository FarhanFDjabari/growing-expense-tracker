package com.farhanfdjabari.growingexpensetracker.ui

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.farhanfdjabari.growingexpensetracker.data.AppDatabase
import com.farhanfdjabari.growingexpensetracker.data.LedgerStore
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Uses the screen the way a first-time user would. Runs on an emulator, because Robolectric never
 * becomes idle while a dialog with a text field is open.
 */
class ExpenseTrackerScreenTest {
    @get:Rule
    val screen = createComposeRule()

    private val database = Room
        .inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver())
        .build()

    @Before
    fun open() {
        val store = LedgerStore(database)
        runBlocking { store.load() }
        val actions = FormActions(
            addTransaction = { store.addTransaction(it) },
            addSource = { store.addSource(it) },
            addCategory = { store.addCategory(it) },
        )
        val money = Money(Currency.getInstance("USD"), Locale.US)
        screen.setContent {
            val book by store.book.collectAsState()
            ExpenseTrackerScreen(book!!, money, LocalDate.of(2027, 1, 3), actions)
        }
    }

    @After
    fun close() = database.close()

    private fun waitFor(text: String) = screen.waitUntil(30_000) {
        screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun addNew(picker: String, addLabel: String, name: String) {
        screen.onNodeWithText(picker).performClick()
        screen.onNodeWithText(addLabel).performClick()
        screen.onNode(hasSetTextAction() and hasText("Name")).performTextInput(name)
        screen.onNodeWithText("Add").performClick()
        waitFor(name)
    }

    @Test
    fun firstExpenseWithNewSourceAndCategory() {
        screen.onNodeWithText("No sources yet").assertIsDisplayed()
        screen.onNodeWithText("Add expense").performClick()
        screen.onNodeWithText("Save").performClick()
        screen.onNodeWithText("Enter an amount above zero", substring = true).assertIsDisplayed()
        screen.onNodeWithText("Choose a source").assertIsDisplayed()

        screen.onNodeWithText("Amount").performTextInput("12.50")
        addNew("Category", "New category", "Food")
        addNew("Source", "New source", "Bank")
        screen.onNodeWithText("Save").performClick()

        waitFor("Sources")
        screen.onNode(hasText("Food") and hasText("-$12.50") and hasText("Bank", substring = true))
            .assertIsDisplayed()
        screen.onNode(hasText("Bank") and hasText("-$12.50")).assertIsDisplayed()
        screen.onNode(hasText("Expenses") and hasText("$12.50")).assertIsDisplayed()
    }

    @Test
    fun refusedAmountIsExplainedAndNotSaved() {
        screen.onNodeWithText("Add expense").performClick()
        screen.onNodeWithText("Amount").performTextInput("99999999999999")
        addNew("Source", "New source", "Bank")
        screen.onNodeWithText("Save").performClick()
        waitFor("This amount is too large")
        screen.onNodeWithText("Cancel").performClick()
        screen.onNodeWithText("No transactions yet").assertIsDisplayed()
    }
}
