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
import calculation.Direction
import calculation.Transaction
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.AppScope
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.reminders.PhoneNotifier
import dev.djabari.growingexpensetracker.ui.Money
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** [hides] leaves out the amount and what it was for, while the app lock is on. */
class PhoneAssistantNotifier(private val app: Context, private val hides: () -> Boolean) : AssistantNotifier {
    private val context get() = Language.localized(app)
    private val manager = NotificationManagerCompat.from(app)
    override val name: String get() = context.getString(R.string.assistant)

    // Checked in isAllowed, which Android's check doesn't recognize.
    @SuppressLint("MissingPermission")
    override fun show(added: Transaction, book: Book) {
        if (!PhoneNotifier.isAllowed(context)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.assistant), NotificationManager.IMPORTANCE_DEFAULT))
        val amount = Money.of(book).of(book.currencyOf(added)).format(if (added.direction == Direction.EXPENSE) -added.amount else added.amount)
        val name = book.details[added.id]?.notes?.takeIf { it.isNotBlank() } ?: added.categoryId?.let { book.categoryNames[it] }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun base() = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_money_out).setContentTitle(context.getString(R.string.assistant_added)).setAutoCancel(true)
        val shown = base().setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), flags))
            .addAction(0, context.getString(R.string.undo), undo(added.id, flags))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(base().build())
        if (!hides()) shown.setContentText(listOfNotNull(amount, name).joinToString(" · "))
        manager.notify(added.id.toString(), ID, shown.build())
    }

    override fun hide(id: Long) = manager.cancel(id.toString(), ID)

    // The number tells the buttons of two payments apart.
    private fun undo(id: Long, flags: Int) =
        PendingIntent.getBroadcast(context, id.hashCode(), Intent(context, AssistantUndoReceiver::class.java).putExtra(AssistantUndoReceiver.ADDED, id), flags)

    private companion object {
        const val CHANNEL = "assistant"
        const val ID = 3
    }
}

/** The button of the notification. */
@AndroidEntryPoint
class AssistantUndoReceiver : BroadcastReceiver() {
    @Inject lateinit var assistant: Assistant
    @Inject @AppScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ADDED, 0)
        val done = goAsync()
        scope.launch {
            try {
                assistant.undoByUser(id)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val ADDED = "added"
    }
}
