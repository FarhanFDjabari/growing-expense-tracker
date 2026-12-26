package dev.djabari.growingexpensetracker.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.FilterType
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.opens
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.SwitchRow

// The structure components of the catalog in SPEC_FORMAT.md.

/** A heading between components. */
@Composable
fun SectionHeader(label: String) {
    Text(
        label, Modifier.padding(start = 4.dp, top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

/** Controls the transaction list on the same screen. */
@Composable
fun FilterBar(
    book: Book, filter: TransactionFilter, onChange: (TransactionFilter) -> Unit, modifier: Modifier = Modifier,
    types: List<FilterType> = Feature.FILTERS,
) {
    ChipRow(modifier) {
        types.forEach { type ->
            when (type) {
                FilterType.DATE -> FilterMenu(
                    stringResource(R.string.date),
                    (Period.entries - Period.ALL_TIME).map { it to it.text() },
                    filter.period.takeIf { it != Period.ALL_TIME },
                    other = if (filter.from != null && filter.until != null) formattedRange(filter.from, filter.until) else null,
                ) { onChange(filter.copy(period = it ?: Period.ALL_TIME, from = null, until = null)) }
                // Not there while there is nothing to pay.
                FilterType.UNPAID -> if (filter.unpaid || book.ledger.transactions.any { !it.paid }) {
                    Chip(stringResource(R.string.unpaid), filter.unpaid) { onChange(filter.copy(unpaid = !filter.unpaid, onlyCounted = filter.onlyCounted && filter.unpaid)) }
                }
                FilterType.DIRECTION -> FilterMenu(
                    stringResource(R.string.direction), Direction.entries.map { it to it.text() }, filter.direction,
                ) { onChange(filter.copy(direction = it, onlyCounted = filter.onlyCounted && it != Direction.TRANSFER)) }
                FilterType.KIND -> FilterMenu(
                    stringResource(R.string.kind), Kind.entries.map { it to it.text() }, filter.kind,
                ) { onChange(filter.copy(kind = it, onlyCounted = filter.onlyCounted && it == null)) }
                FilterType.CATEGORY -> FilterMenu(
                    stringResource(R.string.category),
                    book.categoryNames.toList() + (TransactionFilter.UNCATEGORIZED to stringResource(R.string.uncategorized)), filter.categoryId,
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
private fun <T : Any> FilterMenu(
    label: String, options: List<Pair<T, String>>, selected: T?,
    /** What is chosen now, if it isn't one of [options]. */
    other: String? = null,
    onSelect: (T?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val selectedText = other ?: options.find { it.first == selected }?.second
    Box {
        Chip(
            selectedText ?: label, selectedText != null, role = Role.DropdownList,
            trailing = { Icon(painterResource(R.drawable.ic_expand), null, Modifier.size(18.dp), palette.mutedInk) },
        ) { open = true }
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

/** One action: a full-width button. */
@Composable
fun ActionButton(label: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().opens(MaterialTheme.shapes.medium, Role.Button, onClick).background(palette.primary)
            .heightIn(min = 56.dp).padding(horizontal = Space.edge),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.padding(end = 8.dp).size(20.dp), palette.onPrimary)
        Text(label, color = palette.onPrimary, style = MaterialTheme.typography.titleMedium)
    }
}

class Action(val label: String, @param:DrawableRes val icon: Int, val onClick: () -> Unit)

/** Several actions below each other in the spec: tiles next to each other, so none shouts over the others. */
@Composable
fun ActionTiles(actions: List<Action>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Rows of 3, but never a single one alone in the last row.
        val perRow = if (actions.size == 2 || actions.size == 4) 2 else 3
        actions.chunked(perRow).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                row.forEach { action ->
                    val tint = palette.tints[0]
                    Column(
                        Modifier.weight(1f).fillMaxHeight().opens(MaterialTheme.shapes.medium, Role.Button, action.onClick)
                            .background(tint.container).padding(12.dp),
                        Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(painterResource(action.icon), null, Modifier.size(22.dp), tint.content)
                        Text(action.label, color = tint.content, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** The app-wide setting that counts loans in income, spending and budgets. */
@Composable
fun CountLoansSwitch(book: Book, onChange: (Boolean) -> Unit) {
    Panel(label = null) {
        SwitchRow(
            stringResource(R.string.count_loans), book.settings?.countLoansInTotals == true, onChange,
            Modifier.padding(horizontal = Space.edge),
        )
    }
}
