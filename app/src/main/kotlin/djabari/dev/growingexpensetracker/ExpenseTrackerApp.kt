package djabari.dev.growingexpensetracker

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import djabari.dev.growingexpensetracker.ai.AiChat
import djabari.dev.growingexpensetracker.ai.Gemini
import djabari.dev.growingexpensetracker.ai.InterfaceDesigner
import djabari.dev.growingexpensetracker.ai.KeyVault
import djabari.dev.growingexpensetracker.ai.KeystoreVault
import djabari.dev.growingexpensetracker.ai.TokenUse
import djabari.dev.growingexpensetracker.data.AppDatabase
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.LedgerStore
import djabari.dev.growingexpensetracker.spec.InterfaceStore
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import djabari.dev.growingexpensetracker.ui.read
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ExpenseTrackerApp : Application() {
    private val database by lazy {
        Room.databaseBuilder<AppDatabase>(this, "expenses.db").setDriver(AndroidSQLiteDriver()).build()
    }

    // One of each for the whole app, because they hold the current data in memory.
    val store by lazy { LedgerStore(database) }
    val interfaces by lazy { InterfaceStore(database) }
    val vault: KeyVault by lazy { KeystoreVault(this) }
    val chat by lazy {
        val gemini = Gemini(vault::read, onTokenUse = ::logTokenUse)
        val designer = InterfaceDesigner(gemini, ReadyLayout.BASIC.read(assets))
        AiChat(database, interfaces, designer, { store.book.value ?: Book() }, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }

    /** Counts only, never what was said, and only in debug builds. */
    private fun logTokenUse(use: TokenUse) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Log.d("AI", "$use")
    }
}
