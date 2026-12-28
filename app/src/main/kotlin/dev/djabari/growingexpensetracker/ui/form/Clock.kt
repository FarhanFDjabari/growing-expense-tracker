package dev.djabari.growingexpensetracker.ui.form

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.timeNow
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalTime

/** A clock to choose from, or fields to type in, which also fit a low screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClockDialog(time: LocalTime?, onChange: (LocalTime?) -> Unit, onDismiss: () -> Unit) {
    val start = remember { time ?: timeNow() }
    val state = rememberTimePickerState(start.hour, start.minute, DateFormat.is24HourFormat(LocalContext.current))
    val fits = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= TimePickerDialogDefaults.MinHeightForTimePicker
    var typing by rememberSaveable { mutableStateOf(!fits) }
    TimePickerDialog(
        onDismiss, title = { Text(stringResource(R.string.time), Modifier.padding(bottom = 16.dp), color = palette.mutedInk) },
        confirmButton = {
            TextButton({
                onChange(LocalTime.of(state.hour, state.minute))
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            Row {
                if (time != null) TextButton({
                    onChange(null)
                    onDismiss()
                }) { Text(stringResource(R.string.clear)) }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
        modeToggleButton = if (fits) ({
            TimePickerDialogDefaults.DisplayModeToggle({ typing = !typing }, if (typing) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker)
        }) else null,
        containerColor = palette.panel,
    ) {
        if (typing) TimeInput(state) else TimePicker(state)
    }
}
