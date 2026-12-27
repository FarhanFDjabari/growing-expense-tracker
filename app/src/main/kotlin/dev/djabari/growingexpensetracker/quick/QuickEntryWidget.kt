package dev.djabari.growingexpensetracker.quick

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.R

/** A line to write in and a microphone, on the home screen. It shows no amounts. */
class QuickEntryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = manager.updateAppWidget(ids, views(context))

    companion object {
        private fun name(context: Context) = ComponentName(context, QuickEntryWidget::class.java)

        /** After the language changed. */
        fun drawAll(context: Context) = AppWidgetManager.getInstance(context).updateAppWidget(name(context), views(context))

        fun canOffer(context: Context): Boolean = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

        /** The home screen asks the user where to put it. */
        fun offer(context: Context) = AppWidgetManager.getInstance(context).requestPinAppWidget(name(context), null, null)

        fun views(from: Context): RemoteViews {
            // The launcher only knows the language of the phone.
            val context = Language.localized(from)
            return RemoteViews(context.packageName, R.layout.quick_widget).apply {
                setTextViewText(R.id.quick_text, context.getString(R.string.quick_widget_text))
                setContentDescription(R.id.quick_speak, context.getString(R.string.speak))
                setOnClickPendingIntent(android.R.id.background, QuickEntryActivity.pending(context))
                setOnClickPendingIntent(R.id.quick_speak, QuickEntryActivity.pending(context, QuickEntryActivity.LISTEN))
            }
        }
    }
}
