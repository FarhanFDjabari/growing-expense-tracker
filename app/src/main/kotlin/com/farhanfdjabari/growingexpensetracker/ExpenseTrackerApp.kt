package com.farhanfdjabari.growingexpensetracker

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.farhanfdjabari.growingexpensetracker.data.AppDatabase
import com.farhanfdjabari.growingexpensetracker.data.LedgerStore

class ExpenseTrackerApp : Application() {
    /** One for the whole app, because it holds the current data in memory. */
    val store: LedgerStore by lazy {
        LedgerStore(
            Room.databaseBuilder<AppDatabase>(this, "expenses.db").setDriver(AndroidSQLiteDriver()).build(),
        )
    }
}
