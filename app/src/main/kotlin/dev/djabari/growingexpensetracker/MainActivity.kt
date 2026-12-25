package dev.djabari.growingexpensetracker

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.djabari.growingexpensetracker.ui.ExpenseTracker
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var today by mutableStateOf(LocalDate.now())
    /** The widget or the shortcut asked to add a transaction. */
    private var adding by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app's own background goes on behind the phone's buttons, so Android must not paint a strip there.
        // It does with the automatic style.
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val clear = Color.TRANSPARENT
        enableEdgeToEdge(
            navigationBarStyle = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear),
        )
        // Not after turning the phone: that request was already followed.
        if (savedInstanceState == null) adding = intent.action == ADD
        val app = application as ExpenseTrackerApp
        val store = app.store
        lifecycleScope.launch {
            app.interfaces.load()
            app.chat.load()
            app.payments.load()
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
                    ExpenseTracker(currentBook, store, currentInterface, app.interfaces, app.chat, app.vault, app.backup, app.payments, today, adding, { adding = false })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ADD) adding = true
    }

    companion object {
        const val ADD = "dev.djabari.growingexpensetracker.ADD"
    }
}
