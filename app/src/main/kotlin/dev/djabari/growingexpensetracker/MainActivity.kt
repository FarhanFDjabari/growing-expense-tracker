package dev.djabari.growingexpensetracker

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.assistant.Assistant
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RateKeeper
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.lock.hideInRecents
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.quick.HandedOver
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.ui.ExpenseTracker
import dev.djabari.growingexpensetracker.ui.LocalAppLock
import dev.djabari.growingexpensetracker.ui.LocalAssistant
import dev.djabari.growingexpensetracker.ui.LocalRateKeeper
import dev.djabari.growingexpensetracker.ui.LockGate
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.form.Filled
import dev.djabari.growingexpensetracker.ui.form.ReceiptTools
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var store: LedgerStore
    @Inject lateinit var interfaces: InterfaceStore
    @Inject lateinit var chat: AiChat
    @Inject lateinit var quickEntry: QuickEntrySettings
    @Inject lateinit var assistant: LineAssistant
    @Inject lateinit var phoneAssistant: Assistant
    @Inject lateinit var nano: Nano
    @Inject lateinit var vault: KeyVault
    @Inject lateinit var backup: AutoBackup
    @Inject lateinit var cloud: CloudBackup
    @Inject lateinit var payments: PaymentInbox
    @Inject lateinit var reminders: BillReminders
    @Inject lateinit var rates: RateKeeper
    @Inject lateinit var lock: AppLock
    @Inject lateinit var attachments: AttachmentStore
    @Inject lateinit var receipts: ReceiptTools

    private var today by mutableStateOf(LocalDate.now())
    /** The widget or the shortcut asked to add a transaction. */
    private var adding by mutableStateOf(false)
    /** What was entered already, if [adding] goes on with something. */
    private var addingWith by mutableStateOf<Filled?>(null)
    /** A reminder was tapped, or an assistant opened this. */
    private var showing by mutableStateOf<Destination?>(null)
    /** The budget of the widget that was tapped. */
    private var showingBudget by mutableStateOf<Long?>(null)

    /** Closes the lock while the app is in the background. */
    private var closing: Job? = null

    /** Whether the first screen is there. Until then the splash screen stays. */
    private var ready = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Language.attach(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_ExpenseTracker)
        super.onCreate(savedInstanceState)
        keepSplashUntilReady()
        // The app's own background goes on behind the phone's buttons, so Android must not paint a strip there.
        // It does with the automatic style.
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val clear = Color.TRANSPARENT
        enableEdgeToEdge(
            navigationBarStyle = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear),
        )
        // Not after turning the phone, unless the request was still waiting behind the lock.
        if (savedInstanceState == null || savedInstanceState.getBoolean(WAITING)) follow(intent)
        lifecycleScope.launch {
            interfaces.load()
            // Changing the language starts this activity again.
            interfaces.translate(Language.wordsOfLayouts(this@MainActivity))
            chat.load()
            payments.load()
        }
        lifecycleScope.launch {
            // Every time the app is opened, not only when it starts, because the day may have changed.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                today = LocalDate.now()
                store.addDueRepeats(today)
                payments.deleteOld(System.currentTimeMillis())
                rates.refresh()
            }
        }
        lifecycleScope.launch { lock.isOn.collect(::hideInRecents) }
        setContent {
            ExpenseTrackerTheme {
                val book by store.book.collectAsState()
                val saved by interfaces.saved.collectAsState()
                val currentBook = book
                val currentInterface = saved
                if (currentBook != null && currentInterface != null) {
                    CompositionLocalProvider(LocalRateKeeper provides rates, LocalAppLock provides lock, LocalAssistant provides phoneAssistant) {
                        LockGate(lock) { ExpenseTracker(currentBook, store, currentInterface, interfaces, chat, assistant, nano, vault, backup, cloud, payments, reminders, quickEntry, attachments, today, adding, addingWith, { adding = false }, showing, { showing = null }, showingBudget, { showingBudget = null }, receipts = receipts) }
                    }
                    SideEffect { ready = true }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        closing?.cancel()
        lock.entered()
        // In the background, Android stops the app before it could do this.
        phoneAssistant.start()
    }

    override fun onStop() {
        super.onStop()
        lock.left()
        // Before it is seen again. If Android stops the app in the meantime, it is closed on the way back in.
        closing = lifecycleScope.launch {
            delay(AppLock.STAYS_OPEN)
            lock.check()
        }
    }

    /** It ends as soon as the data is loaded, also in the middle of its animation, so it never makes anyone wait. */
    private fun keepSplashUntilReady() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (ready) content.viewTreeObserver.removeOnPreDrawListener(this)
                return ready
            }
        })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splash ->
                splash.animate().alpha(0f).setDuration(200).withEndAction(splash::remove)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        follow(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(WAITING, adding || showing != null || showingBudget != null)
    }

    override fun onDestroy() {
        // To the one that takes its place. Only then, or a later request would find it.
        if (isChangingConfigurations && adding) HandedOver.entry = addingWith
        super.onDestroy()
    }

    private fun follow(intent: Intent) {
        if (intent.action == ADD) {
            addingWith = HandedOver.take()
            adding = true
        }
        if (intent.action == BILLS) showing = Destination.BILLS
        if (intent.action == SHOW) showing = Destination.entries.find { it.name == intent.getStringExtra(DESTINATION) }
        if (intent.action == BUDGET) showingBudget = intent.getLongExtra(BUDGET_ID, 0)
    }

    companion object {
        const val ADD = "dev.djabari.growingexpensetracker.ADD"
        const val BILLS = "dev.djabari.growingexpensetracker.BILLS"
        const val SHOW = "dev.djabari.growingexpensetracker.SHOW"
        const val DESTINATION = "destination"
        const val BUDGET = "dev.djabari.growingexpensetracker.BUDGET"
        const val BUDGET_ID = "budget"
        private const val WAITING = "waiting"
    }
}
