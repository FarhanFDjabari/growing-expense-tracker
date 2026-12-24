package djabari.dev.growingexpensetracker

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import djabari.dev.growingexpensetracker.data.AppDatabase
import djabari.dev.growingexpensetracker.data.LedgerStore
import djabari.dev.growingexpensetracker.spec.InterfaceStore

class ExpenseTrackerApp : Application() {
    private val database by lazy {
        Room.databaseBuilder<AppDatabase>(this, "expenses.db").setDriver(AndroidSQLiteDriver()).build()
    }

    // One of each for the whole app, because they hold the current data in memory.
    val store by lazy { LedgerStore(database) }
    val interfaces by lazy { InterfaceStore(database) }
}
