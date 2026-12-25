package djabari.dev.growingexpensetracker

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import djabari.dev.growingexpensetracker.ai.AiChat
import djabari.dev.growingexpensetracker.ai.ChosenProvider
import djabari.dev.growingexpensetracker.ai.InterfaceDesigner
import djabari.dev.growingexpensetracker.ai.KeyVault
import djabari.dev.growingexpensetracker.ai.KeystoreVault
import djabari.dev.growingexpensetracker.ai.TokenUse
import djabari.dev.growingexpensetracker.data.AppDatabase
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.LedgerStore
import djabari.dev.growingexpensetracker.payments.PaymentInbox
import djabari.dev.growingexpensetracker.spec.InterfaceStore
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import djabari.dev.growingexpensetracker.transfer.AutoBackup
import djabari.dev.growingexpensetracker.transfer.Backup
import djabari.dev.growingexpensetracker.transfer.ChosenFolder
import djabari.dev.growingexpensetracker.ui.read
import djabari.dev.growingexpensetracker.widget.BudgetWidget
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
