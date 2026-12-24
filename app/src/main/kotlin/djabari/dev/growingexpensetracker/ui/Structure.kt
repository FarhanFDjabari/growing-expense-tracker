package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.FilterType
import djabari.dev.growingexpensetracker.spec.Period
import djabari.dev.growingexpensetracker.spec.TransactionFilter
import djabari.dev.growingexpensetracker.ui.form.SwitchRow

// The structure components of the catalog in SPEC_FORMAT.md. SectionHeader is in Components.kt.

/** Controls the transaction list on the same screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterBar(book: Book, filter: TransactionFilter, onChange: (TransactionFilter) -> Unit, types: List<FilterType> = FilterType.entries) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        types.forEach { type ->
            when (type) {
                FilterType.DATE -> FilterMenu(
                    stringResource(R.string.date),
                    (Period.entries - Period.ALL_TIME).map { it to it.text() },
                    filter.period.takeIf { it != Period.ALL_TIME },
                ) { onChange(filter.copy(period = it ?: Period.ALL_TIME)) }
                FilterType.DIRECTION -> FilterMenu(
                    stringResource(R.string.direction), Direction.entries.map { it to it.text() }, filter.direction,
                ) { onChange(filter.copy(direction = it)) }
                FilterType.KIND -> FilterMenu(
                    stringResource(R.string.kind), Kind.entries.map { it to it.text() }, filter.kind,
                ) { onChange(filter.copy(kind = it)) }
                FilterType.CATEGORY -> FilterMenu(
                    stringResource(R.string.category), book.categoryNames.toList(), filter.categoryId,
                ) { onChange(filter.copy(categoryId = it)) }
                FilterType.SOURCE -> FilterMenu(
                    stringResource(R.string.source), book.sourceNames.toList(), filter.sourceId,
                ) { onChange(filter.copy(sourceId = it)) }
                FilterType.BUDGET -> FilterMenu(
                    stringResource(R.string.budget_post), book.budgetPostNames.toList(), filter.budgetPostId,
                ) { onChange(filter.copy(budgetPostId = it)) }
            }
        }
    }
}

@Composable
private fun <T : Any> FilterMenu(label: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selectedText = options.find { it.first == selected }?.second
    Box {
        FilterChip(selected != null, { open = true }, { Text(selectedText ?: label) })
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.all)) }, {
                onSelect(null)
                open = false
            })
            options.forEach { (value, name) ->
                DropdownMenuItem({ Text(name) }, {
                    onSelect(value)
                    open = false
                })
            }
        }
    }
}

@Composable
fun ActionButton(label: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth()) { Text(label) }
}

/** The app-wide setting that counts loans in income, spending and budgets. */
@Composable
fun CountLoansSwitch(book: Book, onChange: (Boolean) -> Unit) {
    SwitchRow(stringResource(R.string.count_loans), book.settings?.countLoansInTotals == true, onChange)
}
