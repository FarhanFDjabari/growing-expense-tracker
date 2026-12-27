package dev.djabari.growingexpensetracker.settings

import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.reminders.ReminderSettings
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import java.time.LocalDateTime
import java.time.LocalTime

/** The settings of the whole app, for the chat. What needs the user is only read here. */
class AppSettingsDesk(
    private val store: LedgerStore, private val backup: AutoBackup, private val cloud: CloudBackup, private val nano: Nano,
    private val reminders: BillReminders, private val quickEntry: QuickEntrySettings,
) : SettingsDesk {
    override fun read(setting: AppSetting): String? = when (setting) {
        AppSetting.FOLDER_BACKUP -> onOff(backup.state.value.folderName != null)
        AppSetting.FOLDER_BACKUP_EVERY -> every(backup.state.value)
        AppSetting.DRIVE_BACKUP -> onOff(cloud.state.value.folderName != null)
        AppSetting.DRIVE_BACKUP_EVERY -> every(cloud.state.value)
        AppSetting.GEMINI_NANO -> onOff(nano.state.value.on)
        AppSetting.REMINDERS -> onOff(reminders.settings.value.on)
        AppSetting.REMINDER_DAYS_BEFORE -> reminders.settings.value.daysBefore.toString()
        AppSetting.REMINDER_TIME -> reminders.settings.value.time.toString()
        AppSetting.SHAKE -> onOff(quickEntry.state.value.shake)
        AppSetting.DECIMALS -> store.book.value?.settings?.decimals?.toString()
        AppSetting.COUNT_LOANS -> store.book.value?.settings?.countLoansInTotals?.let(::onOff)
        // Known only to Android, or not one of a few values.
        AppSetting.PAYMENTS_FROM_NOTIFICATIONS, AppSetting.LANGUAGE, AppSetting.MAIN_CURRENCY -> null
    }

    override suspend fun write(setting: AppSetting, value: String): Boolean {
        val on = value == "on"
        when (setting) {
            AppSetting.FOLDER_BACKUP_EVERY -> backup.startNew(RepeatEvery.valueOf(value.uppercase()))
            AppSetting.DRIVE_BACKUP_EVERY -> cloud.startNew(RepeatEvery.valueOf(value.uppercase()))
            AppSetting.GEMINI_NANO -> if (on) nano.turnOn() else nano.turnOff()
            AppSetting.REMINDERS -> remind { it.copy(on = on) }
            AppSetting.REMINDER_DAYS_BEFORE -> remind { it.copy(daysBefore = value.toInt()) }
            AppSetting.REMINDER_TIME -> remind { it.copy(time = LocalTime.parse(value)) }
            AppSetting.SHAKE -> quickEntry.openByShaking(on)
            AppSetting.DECIMALS -> return store.setDecimals(value.toInt())
            AppSetting.COUNT_LOANS -> return store.setCountLoansInTotals(on)
            AppSetting.FOLDER_BACKUP, AppSetting.DRIVE_BACKUP, AppSetting.PAYMENTS_FROM_NOTIFICATIONS, AppSetting.LANGUAGE, AppSetting.MAIN_CURRENCY -> return false
        }
        return true
    }

    private fun remind(change: (ReminderSettings) -> ReminderSettings) = reminders.change(change(reminders.settings.value), store.book.value, LocalDateTime.now())

    private fun onOff(on: Boolean) = if (on) "on" else "off"
    private fun every(state: AutoBackup.State) = if (state.folderName == null) null else state.every.name.lowercase()
}
