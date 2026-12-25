package djabari.dev.growingexpensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import djabari.dev.growingexpensetracker.ui.ExpenseTracker
import djabari.dev.growingexpensetracker.ui.design.ExpenseTrackerTheme
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var today by mutableStateOf(LocalDate.now())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ExpenseTrackerApp
        val store = app.store
        lifecycleScope.launch {
            app.interfaces.load()
            app.chat.load()
        }
        lifecycleScope.launch {
            // Every time the app is opened, not only when it starts, because the day may have changed.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                today = LocalDate.now()
                store.addDueRepeats(today)
            }
        }
        setContent {
            ExpenseTrackerTheme {
                val book by store.book.collectAsState()
                val saved by app.interfaces.saved.collectAsState()
                val currentBook = book
                val currentInterface = saved
                if (currentBook != null && currentInterface != null) {
                    ExpenseTracker(currentBook, store, currentInterface, app.interfaces, app.chat, app.vault, today)
                }
            }
        }
    }
}
