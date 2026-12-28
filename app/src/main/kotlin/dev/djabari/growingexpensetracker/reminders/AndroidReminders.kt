package dev.djabari.growingexpensetracker.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import calculation.Transaction
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.AppScope
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.ui.Money
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Not to the minute. That would need a permission of its own, and a bill doesn't need it. */
class PhoneAlarm(private val context: Context) : Alarm {
    override fun set(at: LocalDateTime?) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.REMIND), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) manager.cancel(intent)
        // Also while the phone sleeps, because a reminder in the evening is too late.
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent)
    }
}

class PhoneNotifier(private val app: Context, /** Says only that there is a bill, also on the unlocked phone. */ private val hides: () -> Boolean = { false }) : BillNotifier {
    /** Asked for each time, because the language may have changed. */
    private val context get() = Language.localized(app)
    private val manager = NotificationManagerCompat.from(app)

    // Checked in isAllowed, which Android's check doesn't recognize.
    @SuppressLint("MissingPermission")
    override fun show(bills: List<Transaction>, book: Book, today: LocalDate) {
        if (book.settings == null) return
        if (!isAllowed(context)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT))
        val money = Money.of(book)
        bills.forEach { manager.notify(it.id.toString(), BILL, notification(it, book, money, today)) }
        if (bills.size > 1) manager.notify(SUMMARY, group(bills.size))
    }

    private fun notification(bill: Transaction, book: Book, money: Money, today: LocalDate): Notification {
        // Without a button: nobody should pay a bill they can't see.
        if (hides()) return base().setContentTitle(context.getString(R.string.reminder_hidden)).build()
        val notes = book.details[bill.id]?.notes?.takeIf { it.isNotBlank() }
        val name = notes ?: bill.categoryId?.let { book.categoryNames[it] } ?: context.getString(R.string.a_bill)
        val days = ChronoUnit.DAYS.between(today, bill.dueDate).toInt()
        val title = when {
            days < 0 -> context.getString(R.string.reminder_overdue, name)
            days == 0 -> context.getString(R.string.reminder_today, name)
            days == 1 -> context.getString(R.string.reminder_tomorrow, name)
            else -> context.resources.getQuantityString(R.plurals.reminder_in_days, days, name, days)
        }
        return base().setContentTitle(title)
            .setContentText(context.getString(R.string.reminder_amount, money.of(book.currencyOf(bill)).format(bill.amount), book.sourceNames[bill.sourceId].orEmpty()))
            // Nobody else has to know what is owed to whom.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(base().setContentTitle(context.getString(R.string.reminder_hidden)).build())
            .addAction(0, context.getString(R.string.mark_paid), pay(bill.id)).build()
    }

    private fun group(count: Int) = base().setContentTitle(context.resources.getQuantityString(R.plurals.reminder_bills, count, count))
        .setGroupSummary(true).build()

    private fun base() = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_bill).setGroup(CHANNEL).setAutoCancel(true)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).setAction(MainActivity.BILLS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    private fun pay(id: Long) = PendingIntent.getBroadcast(
        // The ID tells the buttons of two bills apart.
        context, id.hashCode(), Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.PAY).putExtra(ReminderReceiver.BILL_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    override fun keepOnly(unpaid: Set<Long>) {
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.notification.channelId == CHANNEL }
        val bills = shown.filter { it.tag != null }
        val gone = bills.filter { it.tag.toLongOrNull() !in unpaid }
        gone.forEach { manager.cancel(it.tag, BILL) }
        if (gone.isNotEmpty() && gone.size == bills.size) manager.cancel(SUMMARY)
    }

    companion object {
        private const val CHANNEL = "bills"
        private const val BILL = 1
        private const val SUMMARY = 2

        fun isAllowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
}

/** Android calls this at the alarm, for the button of a reminder, and when an alarm may have been lost: after a restart, an update, or a change of the clock. */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var store: LedgerStore
    @Inject lateinit var reminders: BillReminders
    @Inject @AppScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val paid = if (intent.action == PAY) intent.getLongExtra(BILL_ID, 0) else null
        val done = goAsync()
        scope.launch {
            try {
                store.load()
                // Only if it still is one: the reminder may be older than the last change in the app.
                if (paid != null && store.book.value!!.openBills.any { it.id == paid }) store.payBill(paid, LocalDate.now())
                reminders.check(store.book.value!!, LocalDateTime.now())
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val REMIND = "dev.djabari.growingexpensetracker.REMIND"
        const val PAY = "dev.djabari.growingexpensetracker.PAY"
        const val BILL_ID = "bill"
    }
}
