package dev.djabari.growingexpensetracker.ui

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.Wish
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalTime

/** What really became of each setting, whatever the AI says. What the user has to do is below, not here. */
@Composable
internal fun SettingResults(changes: List<SettingChange>) {
    val shown = changes.filter { it.result != SettingChange.Result.USER }
    if (shown.isEmpty()) return
    Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp)) {
        shown.forEach { change ->
            val refused = change.result == SettingChange.Result.REFUSED
            val color = if (refused) palette.danger.content else palette.mutedInk
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (refused) R.drawable.ic_close else R.drawable.ic_check), null, Modifier.padding(end = 8.dp).size(18.dp), color)
                val text = if (refused) R.string.setting_refused else if (change.result == SettingChange.Result.SAME) R.string.setting_same else R.string.setting_done
                Text(stringResource(text, change.setting.text(), Wish(change.setting, change.value).valueText()), color = color, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The same words as in the settings. */
internal val AppSetting.textId: Int get() = when (this) {
    AppSetting.FOLDER_BACKUP, AppSetting.FOLDER_BACKUP_EVERY -> R.string.auto_backup
    AppSetting.DRIVE_BACKUP, AppSetting.DRIVE_BACKUP_EVERY -> R.string.cloud
    AppSetting.GEMINI_NANO -> R.string.nano_title
    AppSetting.REMINDERS, AppSetting.REMINDER_DAYS_BEFORE, AppSetting.REMINDER_TIME -> R.string.reminders
    AppSetting.SHAKE -> R.string.quick_entry_shake
    AppSetting.DECIMALS -> R.string.decimals
    AppSetting.COUNT_LOANS -> R.string.count_loans
    AppSetting.PAYMENTS_FROM_NOTIFICATIONS -> R.string.payments_title
    AppSetting.LANGUAGE -> R.string.language
    AppSetting.MAIN_CURRENCY -> R.string.currencies
}

@Composable
internal fun AppSetting.text(): String = stringResource(textId)

@Composable
internal fun Wish.valueText(): String {
    val time = if (setting == AppSetting.REMINDER_TIME) LocalTime.parse(value).formatted() else ""
    return valueText(LocalResources.current, time)
}

/** [time] is the value of a setting that is a time, as the phone writes it. */
internal fun Wish.valueText(resources: Resources, time: String): String = when (setting) {
    AppSetting.REMINDER_DAYS_BEFORE -> value.toInt().let { if (it == 0) resources.getString(R.string.reminders_only_then) else resources.getQuantityString(R.plurals.days_before, it, it) }
    AppSetting.REMINDER_TIME -> time
    else -> when (value) {
        "on" -> resources.getString(R.string.on)
        "off" -> resources.getString(R.string.off)
        "day" -> resources.getString(R.string.every_day)
        "week" -> resources.getString(R.string.every_week)
        "month" -> resources.getString(R.string.every_month)
        "year" -> resources.getString(R.string.every_year)
        else -> value
    }
}

/** Leads to a screen of its own. */
@Composable
internal fun SettingLink(@StringRes name: Int, @StringRes about: Int, @DrawableRes icon: Int, onClick: () -> Unit) {
    Panel(null) { ItemRow(stringResource(name), details = stringResource(about), onClick = onClick) { IconTile(icon) } }
}

@Composable
internal fun NotHere() {
    Text(stringResource(R.string.setting_not_here), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
}
