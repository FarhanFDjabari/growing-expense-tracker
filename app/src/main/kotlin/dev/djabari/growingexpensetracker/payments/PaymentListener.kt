package dev.djabari.growingexpensetracker.payments

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import dev.djabari.growingexpensetracker.ExpenseTrackerApp
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.launch

/** Android calls this for every notification once the user has allowed it, also while the app is closed. */
class PaymentListener : NotificationListenerService() {
    private var cleaned = 0L

    override fun onNotificationPosted(shown: StatusBarNotification) {
        val app = application as ExpenseTrackerApp
        // Any notification is a chance to delete old payments, because the app itself may stay closed for days.
        val now = System.currentTimeMillis()
        if (now - cleaned > HOUR) {
            cleaned = now
            app.scope.launch { app.payments.deleteOld(now) }
        }
        // First, so the text of any other app is never even looked at.
        if (shown.packageName !in app.payments.apps.value) return
        val notification = shown.notification
        if (notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val text = notification.extras.readable()
        app.scope.launch {
            app.payments.received(
                shown.packageName, InstalledApps.nameOf(app, shown.packageName), text,
                Instant.ofEpochMilli(shown.postTime).atZone(ZoneId.systemDefault()).toLocalDate(), shown.postTime,
            )
        }
    }

    private fun android.os.Bundle.readable(): String {
        val title = getCharSequence(Notification.EXTRA_TITLE)
        val text = getCharSequence(Notification.EXTRA_BIG_TEXT) ?: getCharSequence(Notification.EXTRA_TEXT)
        return listOfNotNull(title, text).joinToString("\n") { it.trim() }
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
    }
}

data class InstalledApp(val packageName: String, val name: String)

/** What the user allowed, and which apps there are. An interface, because a test can't change Android's settings. */
interface PaymentAccess {
    fun isAllowed(context: Context): Boolean
    fun openSettings(context: Context)
    fun apps(context: Context): List<InstalledApp>
}

object InstalledApps : PaymentAccess {
    override fun isAllowed(context: Context): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    /** Only the user can allow it, in Android's own settings. */
    override fun openSettings(context: Context) {
        val listener = ComponentName(context, PaymentListener::class.java).flattenToString()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener)
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        context.startActivity(intent)
    }

    /** Every app with an icon in the launcher, except this one. */
    override fun apps(context: Context): List<InstalledApp> = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName }.distinct().filter { it != context.packageName }
        .map { InstalledApp(it, nameOf(context, it)) }.sortedBy { it.name.lowercase() }

    fun nameOf(context: Context, app: String): String = try {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() }
    } catch (_: PackageManager.NameNotFoundException) {
        app
    }
}

/** The ways a currency is written in a notification. */
internal object Currencies {
    fun marksOf(code: String): Set<String> {
        val currency = Currency.getInstance(code)
        val everywhere = Locale.getAvailableLocales().filter { it.country == code.take(2) || it.language == "en" }.map { currency.getSymbol(it) }
        return (everywhere + code + currency.symbol).filter { it.isNotBlank() }.toSet()
    }
}
