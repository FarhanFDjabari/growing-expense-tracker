package dev.djabari.growingexpensetracker

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.ChosenProvider
import dev.djabari.growingexpensetracker.ai.InterfaceDesigner
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.ai.KeystoreVault
import dev.djabari.growingexpensetracker.ai.TokenUse
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.ChosenFolder
import dev.djabari.growingexpensetracker.ui.read
import dev.djabari.growingexpensetracker.widget.BudgetWidget
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExpenseTrackerApp : Application() {
    /** For work that must go on when a screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database by lazy {
        Room.databaseBuilder<AppDatabase>(this, "expenses.db").setDriver(AndroidSQLiteDriver()).build()
    }

    // One of each for the whole app, because they hold the current data in memory.
    val store by lazy { LedgerStore(database) }
    val interfaces by lazy { InterfaceStore(database) }
    val vault: KeyVault by lazy { KeystoreVault(this) }
    val chat by lazy {
        val provider = ChosenProvider(vault, ::logTokenUse)
        val designer = InterfaceDesigner(provider, ReadyLayout.BASIC.read(assets))
        AiChat(database, interfaces, designer, { store.book.value ?: Book() }, scope)
    }
    val backup by lazy { AutoBackup(getSharedPreferences(AutoBackup.STORE, MODE_PRIVATE), ChosenFolder(this)) }

    val payments by lazy {
        PaymentInbox(database, getSharedPreferences(PaymentInbox.STORE, MODE_PRIVATE)) {
            store.load()
            store.book.value?.settings
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { store.book.filterNotNull().collectLatest { BudgetWidget.drawAll(this@ExpenseTrackerApp, it) } }
        scope.launch {
            // Also after a new folder was chosen. Several changes in a row become one file.
            combine(store.book.filterNotNull(), interfaces.saved.filterNotNull(), backup.state.map { it.folderName }.distinctUntilChanged(), ::Triple)
                .collectLatest { (book, saved, folder) ->
                    if (folder == null || !AutoBackup.isWorthSaving(book)) return@collectLatest
                    delay(3.seconds)
                    // A file that was started is also finished.
                    withContext(NonCancellable) { backup.save(Backup.export(book, saved.spec), LocalDate.now()) }
                }
        }
    }

    /** Counts only, never what was said, and only in debug builds. */
    private fun logTokenUse(use: TokenUse) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Log.d("AI", "$use")
    }
}
