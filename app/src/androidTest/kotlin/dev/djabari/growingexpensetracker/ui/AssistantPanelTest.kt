package dev.djabari.growingexpensetracker.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.Transaction
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.assistant.AssetLayouts
import dev.djabari.growingexpensetracker.assistant.Assistant
import dev.djabari.growingexpensetracker.assistant.AssistantNotifier
import dev.djabari.growingexpensetracker.assistant.FunctionList
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AssistantPanelTest {
    @get:Rule
    val screen = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder<AppDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private val offered = mutableListOf<Boolean>()
    private var asked = 0

    private val functions = object : FunctionList {
        override val isAvailable = true
        override suspend fun offer(on: Boolean) {
            offered += on
        }
    }
    private val notifier = object : AssistantNotifier {
        override val name = "Assistant"
        override fun show(added: Transaction, book: Book) = Unit
        override fun hide(id: Long) = Unit
        override fun show(change: SettingChange) = Unit
        override fun hide(setting: AppSetting) = Unit
        override fun showLayout() = Unit
        override fun hideLayout() = Unit
    }
    private val desk = object : SettingsDesk {
        override fun read(setting: AppSetting) = null
        override suspend fun write(setting: AppSetting, value: String) = false
    }
    private val access = object : ReminderAccess {
        override fun isAllowed(context: Context) = false
        override fun openSettings(context: Context) = Unit

        @Composable
        override fun asker(onAnswer: (Boolean) -> Unit): () -> Unit = { asked++ }
    }

    @After
    fun close() = database.close()

    @Test
    fun theSwitchTurnsItOnAndAsksForNotifications() {
        fun stored(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val assistant = Assistant(
            stored("test_assistant"), LedgerStore(database), PaymentInbox(database, stored("test_payments")) { emptyList() }, desk, InterfaceStore(database), AssetLayouts(context), functions, notifier, { false }, CoroutineScope(Dispatchers.Unconfined),
        )
        screen.setContent { ExpenseTrackerTheme { AssistantPanel(assistant, access) } }
        screen.onNode(isToggleable()).assertIsOff().performClick().assertIsOn()
        assertEquals(listOf(true) to 1, offered to asked)
        screen.onNode(isToggleable()).performClick().assertIsOff()
        assertEquals(listOf(true, false) to 1, offered to asked)
    }
}
