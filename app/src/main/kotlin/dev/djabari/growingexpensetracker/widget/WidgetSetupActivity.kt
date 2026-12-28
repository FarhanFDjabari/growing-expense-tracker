package dev.djabari.growingexpensetracker.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.lock.hideInRecents
import dev.djabari.growingexpensetracker.ui.BuiltInScreen
import dev.djabari.growingexpensetracker.ui.LockGate
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Panel
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Asks what a widget shows. Android opens it when one is added, or when the user reconfigures it. */
@AndroidEntryPoint
class WidgetSetupActivity : ComponentActivity() {
    @Inject lateinit var store: LedgerStore
    @Inject lateinit var lock: AppLock

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Language.attach(this)
    }

    override fun onStart() {
        super.onStart()
        lock.check()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideInRecents(lock.isOn.value)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        // Unless something is chosen, Android doesn't add the widget.
        setResult(RESULT_CANCELED, result)
        if (widget == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        lifecycleScope.launch { store.load() }
        fun choose(budgetPostId: Long) {
            BudgetWidget.choose(this, widget, budgetPostId)
            store.book.value?.let { BudgetWidget.draw(this, it, intArrayOf(widget), lock.isOn.value) }
            setResult(RESULT_OK, result)
            finish()
        }
        setContent {
            ExpenseTrackerTheme { LockGate(lock) {
                val book by store.book.collectAsState()
                BuiltInScreen(stringResource(R.string.widget_setup), onBack = ::finish) {
                    Panel(label = null) {
                        ItemRow(stringResource(R.string.widget_month), onClick = { choose(BudgetWidget.MONTH) }) {
                            IconTile(R.drawable.ic_money_out)
                        }
                        book?.budgetPostNames?.forEach { (id, name) ->
                            ItemRow(name, onClick = { choose(id) }) { LetterTile(name, id) }
                        }
                    }
                }
            } }
        }
    }
}
