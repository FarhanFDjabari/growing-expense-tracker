package com.farhanfdjabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Refusal
import calculation.Transaction
import com.farhanfdjabari.growingexpensetracker.R
import com.farhanfdjabari.growingexpensetracker.data.Book
import com.farhanfdjabari.growingexpensetracker.data.SaveResult
import java.time.LocalDate
import kotlinx.coroutines.launch

/** What a form can ask to be saved. Each returns the saved item, or why it was refused. */
class FormActions(
    val addTransaction: suspend (Transaction) -> SaveResult,
    val addSource: suspend (name: String) -> SaveResult,
    val addCategory: suspend (name: String) -> SaveResult,
)

/**
 * The beginner's expense form: amount, category and source. Hidden fields get their defaults from
 * SPEC_FORMAT.md: today, no budget post and no notes.
 */
@Composable
fun ExpenseForm(
    book: Book,
    money: Money,
    today: LocalDate,
    actions: FormActions,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var amountText by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    // With a single source there is nothing to choose.
    var sourceId by rememberSaveable { mutableStateOf(book.ledger.sources.singleOrNull()?.id) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var refusal by rememberSaveable { mutableStateOf<Refusal?>(null) }
    var saving by remember { mutableStateOf(false) }

    val amount = money.parse(amountText)?.takeIf { it > 0 }

    fun save() {
        tried = true
        val source = sourceId
        if (amount == null || source == null || saving) return
        saving = true
        scope.launch {
            val expense = Transaction(0, amount, Direction.EXPENSE, source, today, categoryId = categoryId)
            when (val result = actions.addTransaction(expense)) {
                is SaveResult.Saved -> onSaved()
                is SaveResult.Refused -> refusal = result.reason
            }
            saving = false
        }
    }

    Column(modifier, Arrangement.spacedBy(12.dp)) {
        AmountField(
            text = amountText,
            onChange = {
                amountText = it
                refusal = null
            },
            error = stringResource(R.string.amount_error).takeIf { tried && amount == null },
        )
        Picker(
            label = stringResource(R.string.category),
            options = book.categoryNames,
            selected = categoryId,
            onSelect = { categoryId = it },
            onAdd = actions.addCategory,
            addLabel = stringResource(R.string.new_category),
            noneLabel = stringResource(R.string.uncategorized),
        )
        Picker(
            label = stringResource(R.string.source),
            options = book.sourceNames,
            selected = sourceId,
            onSelect = { sourceId = it },
            onAdd = actions.addSource,
            addLabel = stringResource(R.string.new_source),
            error = stringResource(R.string.source_error).takeIf { tried && sourceId == null },
        )
        refusal?.let { Text(refusalText(it), color = MaterialTheme.colorScheme.error) }
        Button(::save, Modifier.fillMaxWidth(), enabled = !saving) { Text(stringResource(R.string.save)) }
    }
}

@Composable
private fun AmountField(text: String, onChange: (String) -> Unit, error: String?) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.amount)) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )
}

/** Chooses one item, or creates a new one by name. With a [noneLabel], choosing nothing is allowed too. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(
    label: String,
    options: Map<Long, String>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    onAdd: suspend (name: String) -> SaveResult,
    addLabel: String,
    noneLabel: String? = null,
    error: String? = null,
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }

    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            value = selected?.let { options[it] } ?: noneLabel.orEmpty(),
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
        )
        ExposedDropdownMenu(open, { open = false }) {
            fun choose(id: Long?) {
                onSelect(id)
                open = false
            }
            if (noneLabel != null) DropdownMenuItem({ Text(noneLabel) }, { choose(null) })
            options.forEach { (id, name) -> DropdownMenuItem({ Text(name) }, { choose(id) }) }
            if (noneLabel != null || options.isNotEmpty()) HorizontalDivider()
            DropdownMenuItem({ Text(addLabel) }, {
                open = false
                adding = true
            })
        }
    }

    if (adding) {
        NameDialog(
            title = addLabel,
            onDismiss = { adding = false },
            onConfirm = { name ->
                adding = false
                scope.launch { (onAdd(name) as? SaveResult.Saved)?.let { onSelect(it.id) } }
            },
        )
    }
}

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
        },
        confirmButton = {
            TextButton({ onConfirm(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Only what this form can cause has its own text. */
@Composable
private fun refusalText(reason: Refusal): String = when (reason) {
    Refusal.AMOUNT_TOO_LARGE -> stringResource(R.string.amount_too_large)
    else -> stringResource(R.string.not_saved, reason.name)
}
