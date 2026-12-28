package dev.djabari.growingexpensetracker.ai

import dev.djabari.growingexpensetracker.spec.LowercaseSerializer
import kotlinx.serialization.Serializable

/**
 * The settings that can be changed in the chat. The AI only names them. The app does the rest, and never tells the AI what
 * they are set to. Deleting, importing and keys are left out on purpose.
 */
enum class AppSetting(
    /** What the AI may choose from. */
    val values: List<String>,
    /** For the AI. */
    val description: String,
    /** Those of [values] that need more than a yes: a folder, an account, a permission or an explanation. The user does it with the real switch, which the chat shows. */
    val needsUser: Set<String> = emptySet(),
) {
    FOLDER_BACKUP(listOf("on", "off"), "The automatic backup into a folder on the phone.", setOf("on", "off")),
    FOLDER_BACKUP_EVERY(PERIODS, "How often the backup in the folder starts a new file."),
    DRIVE_BACKUP(listOf("on", "off"), "The automatic backup in the user's own Google Drive.", setOf("on", "off")),
    DRIVE_BACKUP_EVERY(PERIODS, "How often the backup in Google Drive starts a new file."),
    GEMINI_NANO(
        listOf("on", "off"),
        "An AI on the phone itself, without a key, on phones that have it. It reads what the user writes or says about a payment. It can't change the interface or settings.",
        setOf("on"),
    ),
    REMINDERS(listOf("on", "off"), "Notifications about unpaid bills.", setOf("on")),
    REMINDER_DAYS_BEFORE(listOf("0", "1", "3", "7"), "How many days before a bill is due the first reminder comes. 0 is only on that day."),
    REMINDER_TIME(listOf("08:00", "09:00", "12:00", "18:00", "20:00"), "When reminders come."),
    SHAKE(listOf("on", "off"), "Shaking the phone opens a box to write or say a transaction, while the app is open."),
    DECIMALS(listOf("0", "1", "2", "3", "4"), "How many decimals amounts have."),
    COUNT_LOANS(listOf("on", "off"), "Whether money lent and borrowed counts in income, expenses and budgets."),
    PAYMENTS_FROM_NOTIFICATIONS(listOf("on", "off"), "Finds payments in the notifications of apps the user chooses.", setOf("on", "off")),
    LANGUAGE(listOf("english", "indonesian", "phone"), "The language of the app. phone is the one of the phone.", setOf("english", "indonesian", "phone")),
    MAIN_CURRENCY(listOf("choose"), "The currency everything is added up in, and exchange rates.", setOf("choose")),
}

private val PERIODS get() = listOf("day", "week", "month", "year")

internal object AppSettingSerializer : LowercaseSerializer<AppSetting>(AppSetting.entries)

/** What the AI wants a setting to be. */
@Serializable
data class Wish(@Serializable(AppSettingSerializer::class) val setting: AppSetting, val value: String)

/** What became of a [Wish]. */
@Serializable
data class SettingChange(@Serializable(AppSettingSerializer::class) val setting: AppSetting, val value: String, val result: Result, /** To undo it. */ val before: String? = null) {
    enum class Result {
        DONE,
        /** It was like that before. */
        SAME,
        /** The user does it, with the switch below the message. */
        USER,
        /** It doesn't work now, such as fewer decimals than an amount has. */
        REFUSED,
    }
}

/** Reads and changes the real settings. */
interface SettingsDesk {
    /** One of the setting's values, or null if it has none now, such as how often a backup starts that is off. */
    fun read(setting: AppSetting): String?

    /** False if it doesn't work. */
    suspend fun write(setting: AppSetting, value: String): Boolean
}

internal suspend fun SettingsDesk.follow(wishes: List<Wish>): List<SettingChange> = wishes.map { follow(it) }.distinctBy { it.setting }

private suspend fun SettingsDesk.follow(wish: Wish): SettingChange = wish.let { (setting, value) ->
    val before = read(setting)
    when {
        before == value -> SettingChange(setting, value, SettingChange.Result.SAME)
        value in setting.needsUser -> SettingChange(setting, value, SettingChange.Result.USER)
        // Turning it on comes first, and there the user can choose this as well.
        before == null && setting == AppSetting.FOLDER_BACKUP_EVERY -> SettingChange(AppSetting.FOLDER_BACKUP, "on", SettingChange.Result.USER)
        before == null && setting == AppSetting.DRIVE_BACKUP_EVERY -> SettingChange(AppSetting.DRIVE_BACKUP, "on", SettingChange.Result.USER)
        before != null && write(setting, value) -> SettingChange(setting, value, SettingChange.Result.DONE, before)
        else -> SettingChange(setting, value, SettingChange.Result.REFUSED)
    }
}

/** Only what is still as [changes] left it. What the user has set differently since then is their own choice. */
internal suspend fun SettingsDesk.undo(changes: List<SettingChange>) = changes.asReversed().forEach { change ->
    if (change.result == SettingChange.Result.DONE && change.before != null && read(change.setting) == change.value) write(change.setting, change.before)
}

/** For a backup, where the amounts already have those of [WITH_THE_DATA]. What is off is left out, because an import turns nothing off. */
internal fun SettingsDesk.forBackup(): List<Wish> =
    (AppSetting.entries - WITH_THE_DATA).mapNotNull { setting -> read(setting)?.takeIf { it != "off" }?.let { Wish(setting, it) } }

/** Whether this is a setting that an import can bring. A file can say anything. */
internal val Wish.canBeRestored get() = setting !in WITH_THE_DATA && value in setting.values && value != "off"

/**
 * Whether only the user can do it: it needs a folder, an account or a permission, and isn't like that already. How often a
 * backup starts has no value as long as there is none, so that waits for the user, too.
 */
internal fun SettingsDesk.needsUser(wish: Wish) = read(wish.setting).let { now -> now == null || (now != wish.value && wish.value in wish.setting.needsUser) }

// Not a stored value: the enum uses this file while it is created, and then its entries would still be missing in here.
private val WITH_THE_DATA get() = setOf(AppSetting.DECIMALS, AppSetting.COUNT_LOANS)
