package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RateKeeper
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.groupedShape
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.form.AmountKeys
import dev.djabari.growingexpensetracker.ui.form.MainButton
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import dev.djabari.growingexpensetracker.ui.form.TextInput
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Codes with an X belong to no single country. Only these are money; the rest are gold, units of account and test codes. */
private val SHARED_CURRENCIES = setOf("XAF", "XCD", "XCG", "XOF", "XPF")

/** Android looks the name up each time it is asked for one, which is slow for so many. */
private class Named(val code: String, val name: String)

/** Currencies in use today, with the one of the phone's region first. */
private fun currencies(): List<Named> {
    val now = Date()
    val regional = runCatching { Currency.getInstance(Locale.getDefault()) }.getOrNull()
    return Currency.getAvailableCurrencies()
        .filter { !it.currencyCode.startsWith("X") || it.currencyCode in SHARED_CURRENCIES }
        .filter { it.defaultFractionDigits >= 0 && android.icu.util.Currency.isAvailable(it.currencyCode, now, now) }
        .map { Named(it.currencyCode, it.displayName) }.sortedWith(compareBy({ it.code != regional?.currencyCode }, { it.name }))
}

/** The first screen, because no amount means anything without it. */
@Composable
fun CurrencyScreen(onChoose: (Currency) -> Unit) {
    Scaffold(topBar = { AppBar(stringResource(R.string.choose_currency), null) }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).imePadding().padding(horizontal = Space.edge)) {
            Text(stringResource(R.string.currency_text), Modifier.padding(horizontal = 4.dp).padding(bottom = 8.dp), palette.mutedInk)
            CurrencyList(emptyList()) { onChoose(Currency.getInstance(it)) }
        }
    }
}

/** All currencies, with a search. The ones in [first] come before the others. */
@Composable
private fun CurrencyList(first: List<String>, onChoose: (code: String) -> Unit) {
    // Looking up so many names takes a moment, and the screen shouldn't wait for it.
    val all by produceState(emptyList<Named>(), first) {
        value = withContext(Dispatchers.Default) { currencies().sortedBy { currency -> first.indexOf(currency.code).let { if (it < 0) first.size else it } } }
    }
    val touch = rememberTouch()
    var search by rememberSaveable { mutableStateOf("") }
    val found = all.filter {
        it.name.contains(search.trim(), ignoreCase = true) || it.code.contains(search.trim(), ignoreCase = true)
    }
    TextInput(stringResource(R.string.search), search, { search = it })
    LazyColumn(Modifier.padding(top = Space.gap).clip(RoundedCornerShape(topStart = Radius.panel, topEnd = Radius.panel))) {
        itemsIndexed(found, key = { _, it -> it.code }) { index, currency ->
            Box(Modifier.clip(groupedShape(first = false, last = index == found.lastIndex)).background(palette.panel)) {
                ItemRow(currency.name, value = currency.code, onClick = {
                    touch(Touch.CHOOSE)
                    onChoose(currency.code)
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyPicker(book: Book, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    ModalBottomSheet(
        onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = palette.background,
    ) {
        // As high as it gets, whatever a search finds. Otherwise what was found would move away from the finger.
        Column(Modifier.fillMaxHeight().padding(horizontal = Space.edge)) {
            Text(stringResource(R.string.currency), Modifier.padding(start = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
            CurrencyList(book.currencies, onChoose)
        }
    }
}

/** What the interface of this user shows. */
val LocalCurrencyMode = staticCompositionLocalOf { CurrencyMode.SINGLE }

/** An amount in a list. */
class ShownAmount(val text: String, /** What it really is, if [text] is only what that is worth. */ val original: String?)

/**
 * In an interface with a single currency, about what [amount] is [into] that one, with the real amount next to it.
 * Otherwise, or if nobody knows, the real amount. With [plus], what comes in has a sign, too.
 */
@Composable
internal fun shownAmount(amount: Long, currency: String, book: Book, money: Money, into: String = book.main, plus: Boolean = false): ShownAmount {
    val sign = if (plus && amount > 0) "+" else ""
    val own = sign + money.of(currency).format(amount)
    val worth = if (LocalCurrencyMode.current == CurrencyMode.SINGLE && currency != into) book.rates.convert(amount, currency, into) else null
    return if (worth == null) ShownAmount(own, null) else ShownAmount("≈ " + sign + money.of(into).about(worth), own)
}

/** Gets new exchange rates. Null where nothing can, such as in a test. */
val LocalRateKeeper = staticCompositionLocalOf<RateKeeper?> { null }

/** Chooses a currency in a form. One other than the main one also shows its rate, because the totals depend on it. */
@Composable
internal fun CurrencyField(label: String, selected: String, book: Book, store: LedgerStore, onSelect: (String) -> Unit) {
    val keeper = LocalRateKeeper.current
    val scope = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(palette.panel)
                .clickable(role = Role.Button) { choosing = true }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = palette.mutedInk, style = MaterialTheme.typography.bodySmall)
                Text(currencyName(selected), style = MaterialTheme.typography.bodyLarge)
            }
            Icon(painterResource(R.drawable.ic_expand), null, Modifier.size(20.dp), palette.mutedInk)
        }
        if (loading) Text(stringResource(R.string.rates_loading), Modifier.padding(horizontal = 4.dp, vertical = 8.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
        else if (selected != book.main) RateLine(selected, book.main, book, store, Modifier.padding(start = 4.dp))
    }
    if (choosing) CurrencyPicker(book, { choosing = false }) { code ->
        choosing = false
        scope.launch {
            // An amount that is already there can only be converted once there is a rate.
            if (keeper != null && book.rates.rate(code, book.main) == null) {
                loading = true
                keeper.refresh(now = true)
                loading = false
            }
            onSelect(code)
        }
    }
}

private fun currencyName(code: String): String = "$code · ${Currency.getInstance(code).displayName}"

/** What one is worth in the other, how old that is, and a way to say otherwise. */
@Composable
internal fun RateLine(from: String, to: String, book: Book, store: LedgerStore, modifier: Modifier = Modifier) {
    var changing by rememberSaveable { mutableStateOf(false) }
    val rate = book.rates.rate(from, to)
    // The one that is worth more comes first: 1 USD = Rp 18,000 says something, 1 IDR = $0.00006 doesn't.
    val (one, other) = if (rate != null && rate < BigDecimal.ONE) to to from else from to to
    val money = rateMoney(other, book)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (rate == null) Text(stringResource(R.string.rate_missing, from), color = palette.danger.content, style = MaterialTheme.typography.bodyMedium)
            else {
                val date = book.rates.date
                Text(stringResource(R.string.rate_is, one, money.format(checkNotNull(book.rates.rate(one, other)).shown())), style = MaterialTheme.typography.bodyMedium)
                Text(
                    when {
                        book.rates.own(from, to) != null -> stringResource(R.string.rate_own)
                        // From a file that doesn't say.
                        date == null || date == Rates.LONG_AGO -> stringResource(R.string.rate_old)
                        else -> stringResource(R.string.rate_of, date.formatted())
                    },
                    color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        TextButton({ changing = true }) { Text(stringResource(if (rate == null) R.string.rate_enter else R.string.rate_change)) }
    }
    if (changing) RateSheet(one, other, book, store) { changing = false }
}

/** More than amounts have, because 1 EUR is 1.0703 USD. */
private const val RATE_DECIMALS = 6

@Composable
private fun rateMoney(currency: String, book: Book): Money = remember(currency, book.currencies) { Money.of(Settings(currency, RATE_DECIMALS), used = book.currencies) }

/** In the smallest unit of [RATE_DECIMALS], without digits that nobody reads. */
private fun BigDecimal.shown(): Long = setScale(if (this >= BigDecimal(100)) 2 else 4, RoundingMode.HALF_UP).movePointRight(RATE_DECIMALS).toLong()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RateSheet(from: String, to: String, book: Book, store: LedgerStore, onDismiss: () -> Unit) {
    // Nobody knows what 1 rupiah is in dollars, but the other way around they do.
    var turned by rememberSaveable { mutableStateOf(false) }
    val (one, other) = if (turned) to to from else from to to
    val money = rateMoney(other, book)
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    var typed by rememberSaveable { mutableStateOf("") }
    val rate = money.typedAmount(typed)?.takeIf { it > 0 }
    fun set(new: BigDecimal?) {
        onDismiss()
        scope.launch(NonCancellable) {
            store.setOwnRate(one, other, new)
            touch(Touch.DONE)
        }
    }
    ModalBottomSheet(
        onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = palette.panel,
    ) {
        Column(Modifier.padding(horizontal = Space.edge + 4.dp).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.rate_title, one, other), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.rate_text), color = palette.mutedInk)
        }
        TextButton({
            turned = !turned
            typed = ""
        }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.rate_turn)) }
        AmountKeys(typed, false, money, { typed = it }, onNegative = null, placeholder = book.rates.rate(one, other)?.shown()) {
            MainButton(stringResource(R.string.save), enabled = rate != null) { rate?.let { set(BigDecimal.valueOf(it, RATE_DECIMALS)) } }
            if (book.rates.own(one, other) != null) {
                TextButton({ set(null) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.rate_use_table)) }
            }
        }
    }
}

/** Whether there are several, the main one, and what the others in use are worth. */
@Composable
fun CurrenciesScreen(
    book: Book, store: LedgerStore, mode: CurrencyMode,
    /** Null if there is no layout yet. */
    onMode: ((CurrencyMode) -> Unit)?, onBack: () -> Unit,
) {
    val keeper = LocalRateKeeper.current
    val scope = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    fun update() {
        if (keeper == null || loading) return
        scope.launch {
            loading = true
            failed = !keeper.refresh(now = true)
            loading = false
        }
    }
    val others = book.currencies - book.main
    BuiltInScreen(stringResource(R.string.currencies), onBack) {
        Text(stringResource(R.string.currencies_text), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        if (onMode != null) {
            Panel(null) {
                SwitchRow(
                    stringResource(R.string.several_currencies), mode == CurrencyMode.SEVERAL,
                    { onMode(if (it) CurrencyMode.SEVERAL else CurrencyMode.SINGLE) }, Modifier.padding(horizontal = Space.edge),
                )
                Text(
                    if (mode == CurrencyMode.SEVERAL) stringResource(R.string.several_currencies_about) else stringResource(R.string.currencies_single, book.main),
                    Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Panel(stringResource(R.string.main_currency)) {
            ItemRow(currencyName(book.main), details = stringResource(R.string.main_currency_text), onClick = { choosing = true }) { IconTile(R.drawable.ic_currencies) }
        }
        if (mode == CurrencyMode.SEVERAL || others.isNotEmpty()) Panel(stringResource(R.string.rates)) {
            val inside = Modifier.padding(horizontal = Space.edge)
            if (others.isEmpty()) Text(stringResource(R.string.rates_none), inside.padding(bottom = 8.dp), palette.mutedInk)
            others.forEach { key(it) { RateLine(it, book.main, book, store, Modifier.padding(start = Space.edge, end = 4.dp).heightIn(min = 56.dp)) } }
            if (others.isNotEmpty()) {
                if (failed) Text(stringResource(R.string.rates_failed), inside, palette.danger.content, style = MaterialTheme.typography.bodyMedium)
                TextButton(::update, Modifier.padding(horizontal = 4.dp), enabled = !loading) { Text(stringResource(if (loading) R.string.rates_loading else R.string.rates_update)) }
            }
            Text(stringResource(R.string.rates_source), inside, palette.mutedInk, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (choosing) CurrencyPicker(book, { choosing = false }) { code ->
        choosing = false
        scope.launch {
            store.showIn(code)
            if (store.book.value?.withoutRate?.isNotEmpty() == true) update()
        }
    }
}

/** Shows net worth in one of the currencies in use, and with it everything else that is added up. */
@Composable
internal fun CurrencySwitch(book: Book, onChange: (String) -> Unit) {
    val touch = rememberTouch()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.edge - 4.dp).selectableGroup()) {
        book.currencies.sorted().forEach { code ->
            val selected = code == book.main
            // As high as everything that can be tapped, but what is seen is smaller, because it only belongs to the amount.
            Box(
                Modifier.height(44.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton) {
                    if (!selected) touch(Touch.CHOOSE)
                    onChange(code)
                }.padding(horizontal = 4.dp),
                Alignment.Center,
            ) {
                Text(
                    code, Modifier.background(if (selected) palette.onHero.copy(alpha = 0.16f) else Color.Transparent, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    if (selected) palette.onHero else palette.mutedOnHero, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
