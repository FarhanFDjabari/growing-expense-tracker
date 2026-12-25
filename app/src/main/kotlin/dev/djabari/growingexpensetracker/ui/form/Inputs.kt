package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.formatted
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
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
    TextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        singleLine = singleLine,
        shape = MaterialTheme.shapes.medium,
        colors = inputColors(),
    )
}

/**
 * Finds something in a long list while typing. The field keeps its own text, and [onChange] gets it after a short pause:
 * searching takes a moment, and no letter may get lost in it. [text] is what is searched for now.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun SearchInput(text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberTextFieldState(text)
    val changed by rememberUpdatedState(onChange)
    var sent by remember { mutableStateOf(text) }
    LaunchedEffect(text) {
        // Changed by something else, such as a new search.
        if (text != sent) {
            sent = text
            state.setTextAndPlaceCursorAtEnd(text)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.debounce(150).collect {
            if (it != sent) {
                sent = it
                changed(it)
            }
        }
    }
    TextField(
        state, modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.search_history), color = palette.mutedInk) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), palette.mutedInk) },
        trailingIcon = {
            if (state.text.isNotEmpty()) {
                IconButton({ state.clearText() }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear), Modifier.size(20.dp), palette.mutedInk) }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = CircleShape,
        colors = inputColors().copy(focusedIndicatorColor = Color.Transparent),
    )
}

/** For an API key: hidden while typing, and left out of keyboards' suggestions. */
@Composable
internal fun SecretInput(label: String, state: TextFieldState, error: String?) {
    SecureTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        shape = MaterialTheme.shapes.medium,
        colors = inputColors(),
    )
}

/** Inputs look like small panels. The line below appears only while one is used or wrong. */
@Composable
private fun inputColors() = TextFieldDefaults.colors(
    focusedContainerColor = palette.panel,
    unfocusedContainerColor = palette.panel,
    errorContainerColor = palette.panel,
    unfocusedIndicatorColor = Color.Transparent,
)

/** Two or three options that are all worth seeing at once. */
@Composable
internal fun <T> Segments(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().semantics { contentDescription = label }) {
        options.forEachIndexed { index, (value, name) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = palette.selected.container,
                    activeContentColor = palette.selected.content,
                    inactiveContainerColor = palette.panel,
                    activeBorderColor = palette.line,
                    inactiveBorderColor = palette.line,
                ),
            ) { Text(name, maxLines = 1) }
        }
    }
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
    icon: (@Composable (T, name: String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }

    ExposedDropdownMenuBox(open, { open = it }) {
        TextField(
            value = options.find { it.first == selected }?.second.orEmpty(),
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = inputColors(),
        )
        ExposedDropdownMenu(open, { open = false }) {
            options.forEach { (value, name) ->
                DropdownMenuItem({ Text(name) }, {
                    onSelect(value)
                    open = false
                }, leadingIcon = icon?.let { { it(value, name) } })
            }
            if (addNew != null) {
                if (options.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem({ Text(addNew.label) }, {
                    open = false
                    adding = true
                }, leadingIcon = { Icon(painterResource(R.drawable.ic_add), null) })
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
internal fun NameDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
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
    TextField(
        value = date?.formatted() ?: emptyText,
        onValueChange = {},
        readOnly = true,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        trailingIcon = {
            IconButton({ open = true }) {
                Icon(painterResource(R.drawable.ic_calendar), stringResource(R.string.change_of, label), Modifier.size(20.dp))
            }
        },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = inputColors(),
        // The field can't be typed in, so touching it anywhere opens the calendar.
        interactionSource = remember { MutableInteractionSource() }.also { touches ->
            LaunchedEffect(touches) {
                touches.interactions.collect { if (it is PressInteraction.Release) open = true }
            }
        },
    )
    if (open) CalendarDialog(date, onChange, { open = false }, onClear)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarDialog(date: LocalDate?, onChange: (LocalDate) -> Unit, onDismiss: () -> Unit, onClear: (() -> Unit)? = null) {
    // The calendar works in UTC, whatever the phone's time zone.
    val state = rememberDatePickerState(
        (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let {
                    onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            if (onClear != null) {
                TextButton({
                    onClear()
                    onDismiss()
                }) { Text(stringResource(R.string.clear)) }
            }
            TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    ) { DatePicker(state) }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 16.dp))
        Switch(checked, onCheckedChange = null)
    }
}
