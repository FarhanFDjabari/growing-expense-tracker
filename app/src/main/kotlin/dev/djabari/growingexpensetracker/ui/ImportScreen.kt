package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.BackupResult
import dev.djabari.growingexpensetracker.transfer.Csv
import dev.djabari.growingexpensetracker.transfer.DateOrder
import dev.djabari.growingexpensetracker.transfer.ForeignField
import dev.djabari.growingexpensetracker.transfer.ForeignFile
import dev.djabari.growingexpensetracker.transfer.ForeignMapping
import dev.djabari.growingexpensetracker.transfer.ForeignResult
import dev.djabari.growingexpensetracker.transfer.Import
import dev.djabari.growingexpensetracker.transfer.LeftOut
import dev.djabari.growingexpensetracker.transfer.NumberStyle
import dev.djabari.growingexpensetracker.transfer.RowType
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.Choice
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a file turned out to be. */
private sealed interface Opened {
    data class Failed(val result: BackupResult.Broken) : Opened
    data class Restore(val import: Import) : Opened
    data class Foreign(val file: ForeignFile) : Opened
    data object NeedsCurrency : Opened
}

/**
 * Imports a file: this app's own export, or a table from another app. Nothing changes before the user has seen what
 * is in it and what it replaces.
 */
@Composable
fun ImportScreen(bytes: ByteArray?, current: Book, onExport: () -> Unit, onImport: (Import) -> Unit, onBack: () -> Unit) {
    val opened by produceState<Opened?>(null, bytes) { value = withContext(Dispatchers.Default) { open(bytes, current) } }
    var foreign by remember { mutableStateOf<ForeignResult?>(null) }
    BuiltInScreen(stringResource(R.string.import_title), onBack = { if (foreign != null) foreign = null else onBack() }) {
        when (val file = opened) {
            null -> Text(stringResource(R.string.reading_file), color = palette.mutedInk)
            is Opened.Failed -> Failed(file.result)
            Opened.NeedsCurrency -> Message(stringResource(R.string.import_needs_currency))
            is Opened.Restore -> Summary(file.import, emptyList(), current, onExport, onImport)
            is Opened.Foreign -> {
                // Kept here, so going back from the summary doesn't lose it.
                var mapping by remember(file) { mutableStateOf(file.file.guess()) }
                val result = foreign
                if (result == null) Matching(file.file, mapping, { mapping = it }) { foreign = it }
                else Summary(Import(result.book, null), result.leftOut, current, onExport, onImport)
            }
        }
    }
}

private fun open(bytes: ByteArray?, current: Book): Opened {
    val unreadable = Opened.Failed(BackupResult.Broken(BackupResult.Problem.UNREADABLE))
    val table = Csv.read(Csv.decode(bytes ?: return unreadable)) ?: return unreadable
    val header = table.rows.firstOrNull() ?: return unreadable
    if (Backup.isBackup(table)) {
        return when (val result = Backup.read(table)) {
            is BackupResult.Ready -> Opened.Restore(result.import)
            is BackupResult.Broken -> Opened.Failed(result)
        }
    }
    if (header.size < 2 || table.rows.size < 2) return unreadable
    return Opened.Foreign(ForeignFile(table, current.settings ?: return Opened.NeedsCurrency))
}

@Composable
private fun Failed(result: BackupResult.Broken) {
    val line = result.line ?: 0
    Message(
        when (result.problem) {
            BackupResult.Problem.UNREADABLE -> stringResource(R.string.import_unreadable)
            BackupResult.Problem.TOO_NEW -> stringResource(R.string.import_too_new)
            BackupResult.Problem.MISSING_SETTINGS -> stringResource(R.string.import_no_settings)
            BackupResult.Problem.BAD_VALUE -> stringResource(R.string.import_bad_value, line, result.detail)
            BackupResult.Problem.BREAKS_RULE -> stringResource(R.string.import_breaks_rule, line, result.detail)
        },
    )
}

@Composable
private fun Message(text: String) {
    Panel(stringResource(R.string.import_nothing_changed)) {
        Text(text, Modifier.padding(horizontal = Space.edge), style = MaterialTheme.typography.bodyLarge)
    }
}

// ---------- Matching columns ----------

@Composable
private fun Matching(file: ForeignFile, mapping: ForeignMapping, onChange: (ForeignMapping) -> Unit, onDone: (ForeignResult) -> Unit) {
    Text(stringResource(R.string.match_text), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
    val columns = file.header.mapIndexed { index, name -> index to name.ifEmpty { stringResource(R.string.column_number, index + 1) } }
    ForeignField.entries.forEach { field ->
        val needed = field == ForeignField.DATE || field == ForeignField.AMOUNT
        val chosen = mapping.columns[field]
        Choice<Int?>(
            field.text(),
            if (needed) columns else listOf(null to stringResource(R.string.not_in_file)) + columns,
            chosen,
            { column -> onChange(file.withColumns(if (column == null) mapping.columns - field else mapping.columns + (field to column))) },
            stringResource(R.string.choose_column).takeIf { needed && chosen == null },
        )
        if (chosen != null) {
            Text(
                stringResource(R.string.for_example, file.examples(chosen).joinToString(" · ")),
                Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall, maxLines = 2,
            )
        }
    }
    DateQuestion(file, mapping, onChange)
    NumberQuestion(file, mapping, onChange)
    TypeQuestion(file, mapping, onChange)

    val typeColumn = mapping.columns[ForeignField.TYPE]
    val tooManyTypes = typeColumn != null && mapping.types.size > ForeignFile.MAX_TYPES
    Button(
        { file.convert(mapping)?.let(onDone) }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = mapping.dateOrder != null && mapping.numberStyle != null && !tooManyTypes, shape = MaterialTheme.shapes.medium,
    ) { Text(stringResource(R.string.next), style = MaterialTheme.typography.titleMedium) }
}

/** Asked whenever the file fits more than one order, with a date from the file as the example. */
@Composable
private fun DateQuestion(file: ForeignFile, mapping: ForeignMapping, onChange: (ForeignMapping) -> Unit) {
    val column = mapping.columns[ForeignField.DATE] ?: return
    val orders = remember(file, column) { file.dateOrders(mapping.columns) }
    val example = file.examples(column)
    when {
        orders.isEmpty() -> Problem(stringResource(R.string.no_dates_here))
        orders.size > 1 -> Choice(
            stringResource(R.string.which_date),
            orders.map { order -> order to example.firstNotNullOfOrNull { text -> order.read(text)?.let { "$text → ${it.formatted()}" } }.orEmpty() },
            mapping.dateOrder, { onChange(mapping.copy(dateOrder = it)) },
            stringResource(R.string.please_choose).takeIf { mapping.dateOrder == null },
        )
    }
}

@Composable
private fun NumberQuestion(file: ForeignFile, mapping: ForeignMapping, onChange: (ForeignMapping) -> Unit) {
    val column = mapping.columns[ForeignField.AMOUNT] ?: return
    val styles = remember(file, column) { file.numberStyles(mapping.columns) }
    when {
        styles.isEmpty() -> Problem(stringResource(R.string.no_amounts_here))
        // With several styles that agree, the mapping already has one.
        styles.size > 1 && file.unclearAmount(column) != null -> {
            val example = file.unclearAmount(column)!!
            Choice(
                stringResource(R.string.which_amount),
                styles.map { style -> style to "$example → ${file.format(style, example)}" },
                mapping.numberStyle, { onChange(mapping.copy(numberStyle = it)) },
                stringResource(R.string.please_choose).takeIf { mapping.numberStyle == null },
            )
        }
    }
}

@Composable
private fun TypeQuestion(file: ForeignFile, mapping: ForeignMapping, onChange: (ForeignMapping) -> Unit) {
    if (mapping.columns[ForeignField.AMOUNT] == null) return
    if (mapping.columns[ForeignField.TYPE] == null) {
        Panel(label = null) {
            SwitchRow(
                stringResource(R.string.all_expenses), mapping.allExpenses, { onChange(mapping.copy(allExpenses = it)) },
                Modifier.padding(horizontal = Space.edge),
            )
            Text(
                stringResource(R.string.all_expenses_text), Modifier.padding(horizontal = Space.edge),
                palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }
    if (mapping.types.size > ForeignFile.MAX_TYPES) {
        Problem(stringResource(R.string.too_many_types))
        return
    }
    mapping.types.forEach { (value, type) ->
        Choice(
            stringResource(R.string.type_means, value.ifEmpty { stringResource(R.string.empty_value) }),
            RowType.entries.map {
                it to stringResource(
                    when (it) {
                        RowType.INCOME -> R.string.income
                        RowType.EXPENSE -> R.string.expense
                        RowType.TRANSFER -> R.string.transfer
                        RowType.SKIP -> R.string.leave_out
                    },
                )
            },
            type, { onChange(mapping.copy(types = mapping.types + (value to it))) },
        )
    }
}

@Composable
private fun Problem(text: String) {
    Text(text, Modifier.padding(horizontal = 4.dp), palette.danger.content)
}

@Composable
private fun ForeignField.text() = stringResource(
    when (this) {
        ForeignField.DATE -> R.string.date
        ForeignField.AMOUNT -> R.string.amount
        ForeignField.TYPE -> R.string.income_or_expense
        ForeignField.CATEGORY -> R.string.category
        ForeignField.SOURCE -> R.string.source
        ForeignField.DESTINATION -> R.string.destination_column
        ForeignField.NOTES -> R.string.notes
    },
)

// ---------- Summary ----------

@Composable
private fun Summary(import: Import, leftOut: List<Pair<Int, LeftOut>>, current: Book, onExport: () -> Unit, onImport: (Import) -> Unit) {
    var importing by remember { mutableStateOf(false) }
    val replaces = !current.isEmpty()
    Contents(stringResource(R.string.in_this_file), import.book)
    if (leftOut.isNotEmpty()) {
        Panel(pluralStringResource(R.plurals.lines_left_out, leftOut.size, leftOut.size)) {
            Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(4.dp)) {
                leftOut.take(SHOWN).forEach { (line, reason) ->
                    Text(stringResource(R.string.line_reason, line, reason.text()), style = MaterialTheme.typography.bodyMedium)
                }
                if (leftOut.size > SHOWN) Text(pluralStringResource(R.plurals.and_more, leftOut.size - SHOWN, leftOut.size - SHOWN), color = palette.mutedInk)
            }
        }
    }
    if (replaces) {
        Contents(stringResource(R.string.this_is_lost), current)
        OutlinedButton(onExport, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.export_first)) }
    }
    Button(
        {
            importing = true
            onImport(import)
        },
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = !importing && !import.book.isEmpty(), shape = MaterialTheme.shapes.medium,
        colors = if (replaces) ButtonDefaults.buttonColors(palette.danger.content, palette.danger.container) else ButtonDefaults.buttonColors(),
    ) {
        Text(stringResource(if (replaces) R.string.replace_everything else R.string.import_button), style = MaterialTheme.typography.titleMedium)
    }
}

private const val SHOWN = 10

private fun Book.isEmpty() =
    ledger.sources.isEmpty() && ledger.categories.isEmpty() && ledger.budgets.isEmpty() && ledger.transactions.isEmpty()

@Composable
private fun Contents(label: String, book: Book) {
    Panel(label) {
        ItemRow(stringResource(R.string.transactions), value = "${book.ledger.transactions.size}")
        ItemRow(stringResource(R.string.sources), value = "${book.ledger.sources.size}")
        ItemRow(stringResource(R.string.categories), value = "${book.ledger.categories.size}")
        ItemRow(stringResource(R.string.budget_posts), value = "${book.ledger.budgets.size}")
        book.settings?.let { ItemRow(stringResource(R.string.currency), value = it.currency) }
    }
}

@Composable
private fun LeftOut.text() = stringResource(
    when (this) {
        LeftOut.NO_DATE -> R.string.left_no_date
        LeftOut.NO_AMOUNT -> R.string.left_no_amount
        LeftOut.ZERO -> R.string.left_zero
        LeftOut.SKIPPED -> R.string.left_skipped
        LeftOut.NO_DESTINATION -> R.string.left_no_destination
        LeftOut.NOT_ACCEPTED -> R.string.amount_too_large
    },
)
