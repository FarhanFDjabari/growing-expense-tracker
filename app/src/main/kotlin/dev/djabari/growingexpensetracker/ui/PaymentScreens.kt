package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.EntryState
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.payments.PaymentAccess
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import dev.djabari.growingexpensetracker.ui.form.TextInput
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.of
import dev.djabari.growingexpensetracker.ui.form.saveDraft
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Chooses the apps whose notifications are read, after Android allowed it. */
@Composable
fun PaymentSettingsScreen(payments: PaymentInbox, access: PaymentAccess, onBack: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(access.isAllowed(context)) }
    // The user comes back from Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = access.isAllowed(context) }
    val chosen by payments.apps.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }

    BuiltInScreen(stringResource(R.string.payments_title), onBack) {
        Text(pluralStringResource(R.plurals.payments_text, PaymentInbox.KEEP_DAYS, PaymentInbox.KEEP_DAYS), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        if (!allowed) {
            Panel(stringResource(R.string.payments_allow)) {
                Column(Modifier.padding(horizontal = Space.edge)) {
                    Text(stringResource(R.string.payments_allow_text), color = palette.mutedInk)
                    Button({ access.openSettings(context) }, Modifier.padding(vertical = 8.dp)) { Text(stringResource(R.string.payments_open_settings)) }
                    Text(stringResource(R.string.payments_restricted), color = palette.mutedInk, style = MaterialTheme.typography.bodySmall)
                }
            }
            return@BuiltInScreen
        }
        val apps = remember { access.apps(context) }
        TextInput(stringResource(R.string.search), search, { search = it })
        Panel(stringResource(R.string.payments_apps)) {
            // The chosen ones first, but without moving a switch while the screen is open.
            val order = remember(apps) { apps.sortedByDescending { it.packageName in payments.apps.value } }
            val shown = order.filter { it.name.contains(search.trim(), ignoreCase = true) }
            if (shown.isEmpty()) EmptyText(stringResource(R.string.payments_no_app))
            shown.forEach { app ->
                key(app.packageName) {
                    SwitchRow(
                        app.name, app.packageName in chosen, { payments.choose(app.packageName, it) }, Modifier.padding(horizontal = Space.edge),
                    )
                }
            }
        }
    }
}

/** The payments that wait for the user, the newest first. */
@Composable
fun FoundPaymentsScreen(
    payments: PaymentInbox, book: Book, store: LedgerStore, today: LocalDate, onEdit: (TransactionDraft, EntryOrigin) -> Unit, onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val found by payments.found.collectAsState()
    val money = remember(book.settings, book.currencies) { if (book.settings == null) null else Money.of(book) } ?: return
    BuiltInScreen(stringResource(R.string.payments_found), onBack) {
        if (found.isEmpty()) EmptyText(stringResource(R.string.payments_none))
        else Text(
            pluralStringResource(R.plurals.payments_kept, PaymentInbox.KEEP_DAYS, PaymentInbox.KEEP_DAYS), Modifier.padding(horizontal = 4.dp), palette.mutedInk,
            style = MaterialTheme.typography.bodyMedium,
        )
        found.forEach { payment ->
            key(payment.id) {
                val draft = remember(payment, book) { TransactionDraft.of(payment, payments.sourceOf(payment.app), book, money, today) }
                EntryCard(
                    draft, EntryState.OPEN, book, money,
                    save = { built ->
                        store.saveDraft(built, today).also {
                            if (it is SaveResult.Saved) {
                                payments.rememberSource(payment.app, built.first.sourceId)
                                payments.settle(payment.id)
                            }
                        }
                    },
                    onEdit = { onEdit(draft, EntryOrigin.Payment(payment.id, payment.app)) },
                    onDismiss = { scope.launch { payments.settle(payment.id) } },
                    from = "${payment.appName}: ${payment.text}",
                )
            }
        }
    }
}
