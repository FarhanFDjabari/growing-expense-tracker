package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.assistant.Assistant
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.SwitchRow

/** Null where there is none, such as in a test of something else. */
val LocalAssistant = staticCompositionLocalOf<Assistant?> { null }

/** Lets the assistant of the phone use the app. Turned on, it also asks to show notifications, because they say what was recorded. */
@Composable
internal fun AssistantPanel(assistant: Assistant, access: ReminderAccess = PhoneReminderAccess) {
    val context = LocalContext.current
    val isOn by assistant.isOn.collectAsState()
    // It works without, but then the user only sees in the app what was recorded.
    val ask = access.asker {}
    Panel(stringResource(R.string.assistant)) {
        SwitchRow(
            stringResource(R.string.assistant_use), isOn,
            { wanted ->
                assistant.turn(wanted)
                if (wanted && !access.isAllowed(context)) ask()
            },
            Modifier.padding(horizontal = Space.edge),
        )
        Text(stringResource(R.string.assistant_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
    }
}
