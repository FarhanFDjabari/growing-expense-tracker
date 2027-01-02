package dev.djabari.growingexpensetracker.quick

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.ui.AndroidAttachmentPicker
import dev.djabari.growingexpensetracker.ui.AttachmentTools
import dev.djabari.growingexpensetracker.ui.LocalAttachments
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.form.LocalLineAssistant
import dev.djabari.growingexpensetracker.ui.form.LocalReceipts
import dev.djabari.growingexpensetracker.ui.form.QuickEntry
import dev.djabari.growingexpensetracker.ui.form.ReceiptTools
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.rememberLineAssistant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * The quick entry over whatever is on the screen, also another app. Only the sheet can be seen of it. The tile, the widget
 * and the app icon open it.
 */
@AndroidEntryPoint
class QuickEntryActivity : ComponentActivity() {
    @Inject lateinit var store: LedgerStore
    @Inject lateinit var assistant: LineAssistant
    @Inject lateinit var nano: Nano
    @Inject lateinit var vault: KeyVault
    @Inject lateinit var lock: AppLock
    @Inject lateinit var attachments: AttachmentStore
    @Inject lateinit var receipts: ReceiptTools

    private var today by mutableStateOf(LocalDate.now())
    /** Counts how often the user asked to speak right away. */
    private var listening by mutableIntStateOf(0)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Language.attach(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) follow(intent)
        lifecycleScope.launch {
            store.addDueRepeats(today)
            // Without a currency there is nothing to enter yet. The app starts with that.
            if (store.book.value?.settings == null) goOn(Intent(this@QuickEntryActivity, MainActivity::class.java))
        }
        setContent {
            ExpenseTrackerTheme {
                val book = store.book.collectAsState().value?.takeIf { it.settings != null } ?: return@ExpenseTrackerTheme
                val money = remember(book.settings, book.currencies) { Money.of(book) }
                // Here, nobody is told whether attachments are backed up.
                val tools = remember { AttachmentTools(attachments, AndroidAttachmentPicker, isBackedUp = true) }
                CompositionLocalProvider(LocalLineAssistant provides rememberLineAssistant(nano, assistant, vault), LocalAttachments provides tools, LocalReceipts provides receipts) {
                    QuickEntry(
                        book, money, store, today, remember { TransactionDraft.startingWith(book, today) },
                        onAll = {
                            HandedOver.entry = it
                            goOn(Intent(this, MainActivity::class.java).setAction(MainActivity.ADD))
                        },
                        onDismiss = ::leave, listening = listening, hidden = lock.isLocked.collectAsState().value,
                        // The other app shows nothing of it.
                        onSaved = { saved -> Toast.makeText(this, getString(R.string.quick_saved, money.of(store.book.value!!.currencyOf(saved)).format(saved.amount)), Toast.LENGTH_SHORT).show() },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lock.check()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        today = LocalDate.now()
        if (intent.action == LISTEN) listening++
    }

    private fun goOn(app: Intent) {
        startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        leave()
    }

    /** The sheet has moved out already. */
    private fun leave() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        else @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    companion object {
        const val WRITE = "dev.djabari.growingexpensetracker.WRITE"
        const val LISTEN = "dev.djabari.growingexpensetracker.LISTEN"

        fun intent(context: Context, action: String = WRITE): Intent =
            Intent(context, QuickEntryActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun pending(context: Context, action: String = WRITE): PendingIntent =
            PendingIntent.getActivity(context, 0, intent(context, action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
