package djabari.dev.growingexpensetracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import calculation.Direction
import djabari.dev.growingexpensetracker.ExpenseTrackerApp
import djabari.dev.growingexpensetracker.MainActivity
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.Period
import djabari.dev.growingexpensetracker.ui.Money
import djabari.dev.growingexpensetracker.ui.budgetPace
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * One budget post, or this month's spending, on the home screen, with a button to add a transaction.
 *
 * Android's plain widget classes are enough for this. Its library for widgets in Compose would bring several more
 * permissions and a background job system.
 */
class BudgetWidget : AppWidgetProvider() {
    /** When a widget is added, and every few hours, because a new day changes what can be spent per day. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as ExpenseTrackerApp
        val done = goAsync()
        app.scope.launch {
            try {
                app.store.addDueRepeats(LocalDate.now())
                draw(context, app.store.book.value!!, ids)
            } finally {
                done.finish()
            }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) =
        choices(context).edit { ids.forEach { remove(it.toString()) } }

    companion object {
        const val STORE = "widgets"

        /** Shows this month's spending instead of a budget post. */
        const val MONTH = 0L

        private fun choices(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

        fun choose(context: Context, widget: Int, budgetPostId: Long) =
            choices(context).edit(commit = true) { putLong(widget.toString(), budgetPostId) }

        fun drawAll(context: Context, book: Book) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, BudgetWidget::class.java))
            if (ids.isNotEmpty()) draw(context, book, ids)
        }

        fun draw(context: Context, book: Book, ids: IntArray) = ids.forEach { id ->
            val chosen = choices(context).getLong(id.toString(), -1)
            AppWidgetManager.getInstance(context).updateAppWidget(id, views(context, book, chosen, LocalDate.now()))
        }

        /** [chosen] may be a post that was deleted, or none. Then it is the first active post, or else the month. */
        fun views(context: Context, book: Book, chosen: Long, today: LocalDate): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.budget_widget)
            views.setOnClickPendingIntent(R.id.widget, open(context, Intent.ACTION_MAIN))
            views.setOnClickPendingIntent(R.id.widget_add, open(context, MainActivity.ADD))
            val settings = book.settings
            if (settings == null) {
                views.show(context.getString(R.string.app_name), context.getString(R.string.widget_empty), null)
                return views
            }
            val money = Money.of(settings)
            val post = when {
                chosen == MONTH -> null
                chosen in book.budgetPostNames -> chosen
                else -> book.ledger.budgets.find { it.periodOn(today) != null }?.id
            }
            val name = post?.let(book.budgetPostNames::getValue)
            val pace = post?.let { book.budgetPace(it, today) }
            when {
                name == null -> {
                    val spent = book.ledger.total(Direction.EXPENSE, Period.THIS_MONTH.range(today), settings.countLoansInTotals)
                    views.show(context.getString(R.string.widget_month), money.format(spent), null)
                }
                pace == null -> views.show(name, context.getString(R.string.budget_not_active), null)
                else -> {
                    val perDay = pace.perDay(money.whole)
                    views.show(
                        name,
                        if (pace.isOver) context.getString(R.string.over_by, money.format(-pace.left))
                        else context.getString(R.string.left, money.format(pace.left)),
                        if (perDay > 0) context.resources.getQuantityString(R.plurals.widget_per_day, pace.daysLeft, money.format(perDay), pace.daysLeft)
                        else context.getString(R.string.spent_of, money.short(pace.spent), money.short(pace.limit)),
                    )
                    val (bar, other) = if (pace.isOver) R.id.widget_bar_over to R.id.widget_bar else R.id.widget_bar to R.id.widget_bar_over
                    views.setViewVisibility(bar, View.VISIBLE)
                    views.setViewVisibility(other, View.GONE)
                    views.setProgressBar(bar, 100, pace.percent.coerceIn(0, 100).toInt(), false)
                    if (pace.isOver) views.setTextColor(R.id.widget_amount, context.getColor(R.color.widget_danger))
                }
            }
            return views
        }

        private fun RemoteViews.show(name: String, amount: String, details: String?) {
            setTextViewText(R.id.widget_name, name)
            setTextViewText(R.id.widget_amount, amount)
            setTextViewText(R.id.widget_details, details.orEmpty())
            setViewVisibility(R.id.widget_details, if (details == null) View.GONE else View.VISIBLE)
            setViewVisibility(R.id.widget_bar, View.GONE)
            setViewVisibility(R.id.widget_bar_over, View.GONE)
        }

        private fun open(context: Context, action: String): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}
