package com.farhanfdjabari.growingexpensetracker.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import com.farhanfdjabari.growingexpensetracker.R
import com.farhanfdjabari.growingexpensetracker.data.SaveResult
import com.farhanfdjabari.growingexpensetracker.ui.formatted
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Instant
import kotlinx.coroutines.launch

// The basic inputs every form field is made of.

@Composable
internal fun TextInput(
    label: String,
    text: String,
    onChange: (String) -> Unit,
    error: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        singleLine = singleLine,
    )
}

/** Creates a new item from inside a [Choice]. */
internal class AddNew(val label: String, val add: suspend (name: String) -> SaveResult)

/** Chooses one of [options]. With [addNew], a new item can be created by name and is then chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> Choice(
    label: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    error: String? = null,
    addNew: AddNew? = null,
    onAdded: (Long) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }

    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            value = options.find { it.first == selected }?.second.orEmpty(),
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
            options.forEach { (value, name) ->
                DropdownMenuItem({ Text(name) }, {
                    onSelect(value)
                    open = false
                })
            }
            if (addNew != null) {
                if (options.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem({ Text(addNew.label) }, {
                    open = false
                    adding = true
                })
            }
        }
    }

    if (adding && addNew != null) {
        NameDialog(
            title = addNew.label,
            onDismiss = { adding = false },
            onConfirm = { name ->
                adding = false
                scope.launch { (addNew.add(name) as? SaveResult.Saved)?.let { onAdded(it.id) } }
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
        text = { TextInput(stringResource(R.string.name), name, { name = it }) },
        confirmButton = {
            TextButton({ onConfirm(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Shows a date and changes it in a calendar. With [onClear], it can also be left empty. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateInput(
    label: String,
    date: LocalDate?,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = "",
    error: String? = null,
    onClear: (() -> Unit)? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = date?.formatted() ?: emptyText,
        onValueChange = {},
        readOnly = true,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        trailingIcon = { TextButton({ open = true }) { Text(stringResource(R.string.change)) } },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
    )
    if (open) {
        // The calendar works in UTC, whatever the phone's time zone.
        val state = rememberDatePickerState(
            (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                if (onClear != null) {
                    TextButton({
                        onClear()
                        open = false
                    }) { Text(stringResource(R.string.clear)) }
                }
                TextButton({ open = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(state) }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}
