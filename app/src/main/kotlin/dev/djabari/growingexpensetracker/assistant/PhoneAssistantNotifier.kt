package dev.djabari.growingexpensetracker.assistant

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import calculation.Direction
import calculation.Transaction
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.AppScope
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.Wish
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.reminders.PhoneNotifier
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.textId
import dev.djabari.growingexpensetracker.ui.valueText
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** [hides] leaves out the amount and what it was for, while the app lock is on. A setting says nothing about money. */
class PhoneAssistantNotifier(private val app: Context, private val hides: () -> Boolean) : AssistantNotifier {
    private val context get() = Language.localized(app)
    private val manager = NotificationManagerCompat.from(app)
    override val name: String get() = context.getString(R.string.assistant)

    override fun show(added: Transaction, book: Book) {
        val amount = Money.of(book).of(book.currencyOf(added)).format(if (added.direction == Direction.EXPENSE) -added.amount else added.amount)
        val name = book.details[added.id]?.notes?.takeIf { it.isNotBlank() } ?: added.categoryId?.let { book.categoryNames[it] }
        show(added.id.toString(), R.string.assistant_added, if (hides()) null else listOfNotNull(amount, name).joinToString(" · ")) { putExtra(AssistantUndoReceiver.ADDED, added.id) }
    }

    override fun hide(id: Long) = manager.cancel(id.toString(), ID)

    override fun show(change: SettingChange) {
        val time = if (change.setting == AppSetting.REMINDER_TIME) LocalTime.parse(change.value).formatted(context, context.resources.configuration.locales[0]) else ""
        val text = "${context.getString(change.setting.textId)}: ${Wish(change.setting, change.value).valueText(context.resources, time)}"
        show(change.setting.name, R.string.assistant_changed, text) { putExtra(AssistantUndoReceiver.CHANGED, Json.encodeToString(change)) }
    }

    override fun hide(setting: AppSetting) = manager.cancel(setting.name, ID)

    override fun showLayout() = show(LAYOUT, R.string.assistant_changed, context.getString(R.string.assistant_layout)) { putExtra(AssistantUndoReceiver.LAYOUT, true) }

    override fun hideLayout() = manager.cancel(LAYOUT, ID)

    /** [undo] says what the button takes back, and [tag] tells two of them apart. */
    // Checked in isAllowed, which Android's check doesn't recognize.
    @SuppressLint("MissingPermission")
    private fun show(tag: String, title: Int, text: String?, undo: Intent.() -> Intent) {
        if (!PhoneNotifier.isAllowed(context)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.assistant), NotificationManager.IMPORTANCE_DEFAULT))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val undoing = Intent(context, AssistantUndoReceiver::class.java).setData("undo:$tag".toUri()).undo()
        fun base() = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_money_out).setContentTitle(context.getString(title)).setAutoCancel(true)
        val shown = base().setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), flags))
            .addAction(0, context.getString(R.string.undo), PendingIntent.getBroadcast(context, 0, undoing, flags))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(base().build())
        if (text != null) shown.setContentText(text)
        manager.notify(tag, ID, shown.build())
    }

    private companion object {
        const val CHANNEL = "assistant"
        const val ID = 3
        const val LAYOUT = "layout"
    }
}

/** The button of the notification. */
@AndroidEntryPoint
class AssistantUndoReceiver : BroadcastReceiver() {
    @Inject lateinit var assistant: Assistant
    @Inject @AppScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ADDED, 0)
        val change = intent.getStringExtra(CHANGED)?.let { Json.decodeFromString<SettingChange>(it) }
        val done = goAsync()
        scope.launch {
            try {
                when {
                    intent.getBooleanExtra(LAYOUT, false) -> assistant.undoLayoutByUser()
                    change != null -> assistant.undoByUser(change)
                    else -> assistant.undoByUser(id)
                }
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val ADDED = "added"
        const val CHANGED = "changed"
        const val LAYOUT = "layout"
    }
}
