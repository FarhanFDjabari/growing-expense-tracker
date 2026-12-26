package dev.djabari.growingexpensetracker.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.reminders.PhoneNotifier
import dev.djabari.growingexpensetracker.reminders.ReminderSettings
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Whether the user lets the app notify them. An interface, because a test can't answer Android's question. */
interface ReminderAccess {
    fun isAllowed(context: Context): Boolean

    /** Returns what asks the user, if Android still lets the app ask. */
    @Composable
    fun asker(onAnswer: (allowed: Boolean) -> Unit): () -> Unit
    fun openSettings(context: Context)
}

object PhoneReminderAccess : ReminderAccess {
    override fun isAllowed(context: Context): Boolean = PhoneNotifier.isAllowed(context)

    @Composable
    override fun asker(onAnswer: (Boolean) -> Unit): () -> Unit {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onAnswer)
        // Before Android 13 every app may, unless the user turned it off.
        return { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onAnswer(false) }
    }

    override fun openSettings(context: Context) =
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
}

/** Turns the reminders on, and says when they come. */
@Composable
fun ReminderScreen(reminders: BillReminders, book: Book, access: ReminderAccess, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by reminders.settings.collectAsState()
    var allowed by remember { mutableStateOf(access.isAllowed(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    // The user may come back from Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = access.isAllowed(context) }
    fun change(new: ReminderSettings) = reminders.change(new, book, LocalDateTime.now())
    val ask = access.asker { yes ->
        allowed = yes
        denied = !yes
        if (yes) change(settings.copy(on = true))
    }

    BuiltInScreen(stringResource(R.string.reminders), onBack) {
        Text(stringResource(R.string.reminders_text), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        Panel(null) {
            SwitchRow(
                stringResource(R.string.reminders_on), settings.on,
                { on -> if (on && !allowed) ask() else change(settings.copy(on = on)) }, Modifier.padding(horizontal = Space.edge),
            )
        }
        // Turned on here means nothing if Android says no.
        if (!allowed && (denied || settings.on)) {
            Panel(stringResource(R.string.reminders_blocked)) {
                Column(Modifier.padding(horizontal = Space.edge)) {
                    Text(stringResource(R.string.reminders_blocked_text), color = palette.mutedInk)
                    Button({ access.openSettings(context) }, Modifier.padding(vertical = 8.dp)) { Text(stringResource(R.string.reminders_open_settings)) }
                }
            }
        }
        if (!settings.on) return@BuiltInScreen
        Panel(stringResource(R.string.reminders_when)) {
            Text(stringResource(R.string.reminders_when_text), Modifier.padding(horizontal = Space.edge).padding(bottom = 8.dp), palette.mutedInk)
            ChipRow {
                ReminderSettings.DAYS_BEFORE.forEach { days ->
                    Chip(if (days == 0) stringResource(R.string.reminders_only_then) else pluralStringResource(R.plurals.days_before, days, days), days == settings.daysBefore) {
                        change(settings.copy(daysBefore = days))
                    }
                }
            }
        }
        Panel(stringResource(R.string.reminders_time)) {
            ChipRow { ReminderSettings.TIMES.forEach { time -> Chip(time.text(), time == settings.time) { change(settings.copy(time = time)) } } }
        }
    }
}

/** As the phone writes it: 18:00 or 6:00 PM. */
@Composable
private fun LocalTime.text(): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale))
}
