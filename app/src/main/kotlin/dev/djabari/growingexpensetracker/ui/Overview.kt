package dev.djabari.growingexpensetracker.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import calculation.Kind
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.PICKS
import dev.djabari.growingexpensetracker.spec.whereIs
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch

/** What a feature is called, on its own screen as well as wherever it is listed. */
@Composable
internal fun Feature.title(): String = stringResource(
    when (this) {
        Feature.HISTORY -> R.string.history
        Feature.NET_WORTH -> R.string.charts
        Feature.BILLS -> R.string.bills_and_subscriptions
        Feature.SOURCES -> R.string.accounts
        Feature.BUDGETS -> R.string.budget_posts
        Feature.LOANS -> R.string.loans
        Feature.CATEGORIES -> R.string.categories
    },
)

@Composable
private fun Feature.about(): String = stringResource(
    when (this) {
        Feature.HISTORY -> R.string.about_history
        Feature.NET_WORTH -> R.string.about_charts
        Feature.BILLS -> R.string.about_bills
        Feature.SOURCES -> R.string.about_accounts
        Feature.BUDGETS -> R.string.about_budgets
        Feature.LOANS -> R.string.about_loans
        Feature.CATEGORIES -> R.string.about_categories
    },
)

@get:DrawableRes
private val Feature.icon: Int
    get() = when (this) {
        Feature.HISTORY -> R.drawable.ic_history
        Feature.NET_WORTH -> R.drawable.ic_chart
        Feature.BILLS -> R.drawable.ic_bill
        Feature.SOURCES -> R.drawable.ic_wallet
        Feature.BUDGETS -> R.drawable.ic_budget
        Feature.LOANS -> R.drawable.ic_loan
        Feature.CATEGORIES -> R.drawable.ic_category
    }

/** What is waiting in it, if that is worth knowing. */
@Composable
private fun Feature.state(book: Book): String? {
    val count = remember(this, book) {
        when (this) {
            Feature.BILLS -> book.ledger.transactions.count { !it.paid }
            Feature.BUDGETS -> book.ledger.budgets.size
            Feature.LOANS -> book.ledger.transactions.count { (it.kind == Kind.LENT || it.kind == Kind.BORROWED) && book.ledger.outstanding(it.id) > 0 }
            else -> 0
        }
    }
    if (count == 0) return null
    val text = when (this) {
        Feature.BILLS -> R.plurals.count_unpaid
        Feature.LOANS -> R.plurals.count_open
        else -> R.plurals.count_budgets
    }
    return pluralStringResource(text, count, count)
}

/**
 * Everything the app can do, and where it is in the layout of this user. It is worked out when it is seen, so it is right
 * even in an old message. Whatever the layout hides opens as well. Before there is a layout, [spec] is null and nothing opens.
 */
@Composable
internal fun Overview(
    spec: InterfaceSpec?, book: Book, onOpen: (Feature) -> Unit, onPayments: () -> Unit, onReminders: () -> Unit, onCurrencies: () -> Unit, onData: () -> Unit,
    /** Asks the AI to show a hidden one, by its name. Null if that isn't possible now. */
    onAdd: ((String) -> Unit)?,
) {
    Panel(null) {
        // In the order in which most people come to need them.
        (PICKS + (Feature.entries - PICKS.toSet())).forEach { feature ->
            val name = feature.title()
            val home = spec?.whereIs(feature)?.screen
            val state = if (spec == null) null else feature.state(book)
            val place = when {
                spec == null -> null
                home == null -> stringResource(R.string.not_in_layout)
                // Its own name again would say nothing.
                home.title.equals(name, ignoreCase = true) -> null
                else -> stringResource(R.string.on_your_screen, home.title)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemRow(
                    name, Modifier.weight(1f), details = listOfNotNull(state, place).joinToString(" · ").ifEmpty { feature.about() },
                    onClick = if (spec == null) null else ({ onOpen(feature) }),
                ) { IconTile(feature.icon) }
                if (spec != null && home == null && onAdd != null) {
                    TextButton({ onAdd(name) }, Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.add_to_layout)) }
                } else if (spec != null) Opens()
            }
        }
        if (spec != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemRow(stringResource(R.string.payments_title), Modifier.weight(1f), details = stringResource(R.string.about_payments), onClick = onPayments) {
                    IconTile(R.drawable.ic_money_in)
                }
                Opens()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemRow(stringResource(R.string.reminders), Modifier.weight(1f), details = stringResource(R.string.reminders_about), onClick = onReminders) {
                    IconTile(R.drawable.ic_calendar)
                }
                Opens()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemRow(stringResource(R.string.currencies), Modifier.weight(1f),
                    details = if (spec.currencies == CurrencyMode.SEVERAL) stringResource(R.string.several_currencies_about) else stringResource(R.string.currencies_single, book.main), onClick = onCurrencies) {
                    IconTile(R.drawable.ic_currencies)
                }
                Opens()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemRow(stringResource(R.string.your_data), Modifier.weight(1f), details = stringResource(R.string.about_data), onClick = onData) {
                    IconTile(R.drawable.ic_settings)
                }
                Opens()
            }
        }
    }
}

@Composable
private fun Opens() = Icon(painterResource(R.drawable.ic_open), null, Modifier.padding(end = Space.edge).size(18.dp), palette.mutedInk)

/**
 * The user says what the app is for, and gets a layout with exactly that: at the first start, or later instead of the
 * layout they have. [onDescribe] is only there at the first start, and [onBack] only later.
 */
@Composable
internal fun PickScreen(
    start: Set<Feature>, startCurrencies: CurrencyMode, onDone: (Set<Feature>, CurrencyMode) -> Unit, onDescribe: (() -> Unit)?, onBack: (() -> Unit)?,
) {
    var several by rememberSaveable { mutableStateOf(startCurrencies == CurrencyMode.SEVERAL) }
    var picked by rememberSaveable { mutableStateOf<List<Feature>>(ArrayList(start)) }
    Scaffold(
        topBar = {
            if (onBack != null) AppBar(stringResource(R.string.pick_title), onBack)
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(palette.background).navigationBarsPadding().padding(horizontal = Space.edge, vertical = 8.dp)) {
                Button(
                    { onDone(picked.toSet(), if (several) CurrencyMode.SEVERAL else CurrencyMode.SINGLE) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = picked.isNotEmpty(), shape = MaterialTheme.shapes.medium,
                ) { Text(stringResource(if (onBack == null) R.string.show_my_app else R.string.use_layout), style = MaterialTheme.typography.titleMedium) }
                if (onDescribe != null) TextButton(onDescribe, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.describe_instead)) }
            }
        },
    ) { insets ->
        Column(
            Modifier.padding(insets).verticalScroll(rememberScrollState()).padding(horizontal = Space.edge, vertical = 16.dp),
            Arrangement.spacedBy(Space.gap),
        ) {
            Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp)) {
                if (onBack == null) Text(stringResource(R.string.chat_first_title), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(if (onBack == null) R.string.pick_text else R.string.pick_replaces), color = palette.mutedInk, style = MaterialTheme.typography.bodyLarge)
            }
            PICKS.forEach { feature ->
                PickRow(
                    if (feature == Feature.HISTORY) R.drawable.ic_add else feature.icon, feature.pickTitle(),
                    if (feature == Feature.HISTORY) stringResource(R.string.about_everyday) else feature.about(), feature in picked,
                ) { picked = ArrayList(if (it) picked + feature else picked - feature) }
            }
            // Not a part of the app, but something about all of them.
            PickRow(R.drawable.ic_currencies, stringResource(R.string.several_currencies), stringResource(R.string.several_currencies_about), several) { several = it }
        }
    }
}

@Composable
private fun PickRow(@DrawableRes icon: Int, title: String, about: String, isPicked: Boolean, onChange: (Boolean) -> Unit) {
    val touch = rememberTouch()
    val color by animateColorAsState(if (isPicked) palette.selected.container else palette.panel, Motion.screen(), label = "picked")
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color)
            .toggleable(isPicked, role = Role.Checkbox) {
                touch(if (it) Touch.ON else Touch.OFF)
                onChange(it)
            }
            .padding(start = Space.edge, end = 12.dp, top = 12.dp, bottom = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            val content = if (isPicked) palette.selected.content else palette.ink
            Text(title, color = content, style = MaterialTheme.typography.bodyLarge)
            Text(about, color = if (isPicked) content else palette.mutedInk, style = MaterialTheme.typography.bodySmall)
        }
        Box { Checkbox(isPicked, null) }
    }
}

/** Someone new doesn't think of a history, but of what they spend. */
@Composable
internal fun Feature.pickTitle(): String = if (this == Feature.HISTORY) stringResource(R.string.income_and_expenses) else title()
