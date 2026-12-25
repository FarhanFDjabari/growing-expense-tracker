package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.groupedShape
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.TextInput
import java.util.Currency
import java.util.Date
import java.util.Locale

/** Codes with an X belong to no single country. Only these are money; the rest are gold, units of account and test codes. */
private val SHARED_CURRENCIES = setOf("XAF", "XCD", "XCG", "XOF", "XPF")

/** Currencies in use today, with the one of the phone's region first. */
private fun currencies(): List<Currency> {
    val now = Date()
    val regional = runCatching { Currency.getInstance(Locale.getDefault()) }.getOrNull()
    return Currency.getAvailableCurrencies()
        .filter { !it.currencyCode.startsWith("X") || it.currencyCode in SHARED_CURRENCIES }
        .filter { it.defaultFractionDigits >= 0 && android.icu.util.Currency.isAvailable(it.currencyCode, now, now) }
        .sortedWith(compareBy({ it != regional }, { it.displayName }))
}

/** The first screen. The choice is final, so it is confirmed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyScreen(onChoose: (code: String, decimals: Int) -> Unit) {
    val all = remember { currencies() }
    var search by rememberSaveable { mutableStateOf("") }
    var asking by remember { mutableStateOf<Currency?>(null) }
    val found = all.filter {
        it.displayName.contains(search.trim(), ignoreCase = true) || it.currencyCode.contains(search.trim(), ignoreCase = true)
    }

    Scaffold(topBar = { TopAppBar({ Text(stringResource(R.string.choose_currency), style = MaterialTheme.typography.headlineMedium) }) }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).imePadding().padding(horizontal = 16.dp)) {
            TextInput(stringResource(R.string.search), search, { search = it })
            LazyColumn(Modifier.padding(top = Space.gap).clip(RoundedCornerShape(topStart = Radius.panel, topEnd = Radius.panel))) {
                itemsIndexed(found, key = { _, it -> it.currencyCode }) { index, currency ->
                    Box(Modifier.clip(groupedShape(first = false, last = index == found.lastIndex)).background(palette.panel)) {
                        ItemRow(currency.displayName, value = currency.currencyCode, onClick = { asking = currency })
                    }
                }
            }
        }
    }
    asking?.let { currency ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.use_currency, currency.displayName, currency.currencyCode)) },
            text = { Text(stringResource(R.string.currency_is_final)) },
            confirmButton = {
                TextButton({ onChoose(currency.currencyCode, currency.defaultFractionDigits) }) {
                    Text(stringResource(R.string.use))
                }
            },
            dismissButton = { TextButton({ asking = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
