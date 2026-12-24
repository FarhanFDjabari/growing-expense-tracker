package com.farhanfdjabari.growingexpensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.farhanfdjabari.growingexpensetracker.ui.ExpenseTrackerScreen
import com.farhanfdjabari.growingexpensetracker.ui.FormActions
import com.farhanfdjabari.growingexpensetracker.ui.Money
import java.time.LocalDate
import java.util.Currency
import kotlinx.coroutines.launch

// Placeholder until the user can choose. It must not follow the phone's region: changing the region
// would then change what the stored amounts mean.
private val currency = Currency.getInstance("USD")

class MainActivity : ComponentActivity() {
    private var today by mutableStateOf(LocalDate.now())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = (application as ExpenseTrackerApp).store
        lifecycleScope.launch {
            // Every time the app is opened, not only when it starts, because the day may have changed.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                today = LocalDate.now()
                store.addDueRepeats(today)
            }
        }
        val actions = FormActions(
            addTransaction = { store.addTransaction(it) },
            addSource = { store.addSource(it) },
            addCategory = { store.addCategory(it) },
        )
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                val book by store.book.collectAsState()
                val money = remember { Money(currency) }
                book?.let { ExpenseTrackerScreen(it, money, today, actions) }
            }
        }
    }
}
