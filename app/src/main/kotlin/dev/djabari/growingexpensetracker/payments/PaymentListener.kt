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
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.AppScope
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Android calls this for every notification once the user has allowed it, also while the app is closed. */
@AndroidEntryPoint
class PaymentListener : NotificationListenerService() {
    @Inject lateinit var payments: PaymentInbox
    @Inject @AppScope lateinit var scope: CoroutineScope
    private var cleaned = 0L

    override fun onNotificationPosted(shown: StatusBarNotification) {
        // Any notification is a chance to delete old payments, because the app itself may stay closed for days.
        val now = System.currentTimeMillis()
        if (now - cleaned > HOUR) {
            cleaned = now
            scope.launch { payments.deleteOld(now) }
        }
        // First, so the text of any other app is never even looked at.
        if (shown.packageName !in payments.apps.value) return
        read(listOf(shown))
    }

    /** Android starts this again after it had stopped the app, but it doesn't repeat what was shown in the meantime. */
    override fun onListenerConnected() {
        val now = System.currentTimeMillis()
        payments.connected(now)
        val there = try {
            activeNotifications.orEmpty()
        } catch (_: SecurityException) {
            // Disconnected again already.
            return
        }
        read(there.filter { payments.isMissed(it.packageName, it.postTime, now) }.sortedBy { it.postTime })
    }

    /** One after the other, the oldest first. */
    private fun read(shown: List<StatusBarNotification>) {
        val texts = shown.filter { it.notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) == 0 }
            .map { it to it.notification.extras.readable() }
        if (texts.isEmpty()) return
        scope.launch {
            texts.forEach { (one, text) ->
                val day = Instant.ofEpochMilli(one.postTime).atZone(ZoneId.systemDefault()).toLocalDate()
                payments.received(one.packageName, InstalledApps.nameOf(this@PaymentListener, one.packageName), text, day, one.postTime)
            }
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

/** The ways a currency is written in a notification, or by the user. */
internal object Currencies {
    // Asking every locale takes a moment, and the answer never changes.
    private val known = ConcurrentHashMap<String, Set<String>>()

    fun marksOf(code: String): Set<String> = known.getOrPut(code) { find(code) }

    private fun find(code: String): Set<String> {
        val currency = Currency.getInstance(code)
        val everywhere = Locale.getAvailableLocales().filter { it.country == code.take(2) || it.language == "en" }.map { currency.getSymbol(it) }
        return (everywhere + code + currency.symbol).filter { it.isNotBlank() }.toSet()
    }
}
