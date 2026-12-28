package dev.djabari.growingexpensetracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import calculation.Direction
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.AppScope
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.ui.BudgetPace
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.budgetPace
import dev.djabari.growingexpensetracker.ui.countLoans
import dev.djabari.growingexpensetracker.ui.design.aroundNumber
import dev.djabari.growingexpensetracker.ui.short
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class WidgetShape(val layout: Int) {
    ADD(R.layout.budget_widget_add),
    ROW(R.layout.budget_widget_row),
    FULL(R.layout.budget_widget_full),
}

/** In dp, as the launcher reports it for the phone held upright. */
data class WidgetSize(val width: Int, val height: Int, val fontScale: Float = 1f) {
    val shape: WidgetShape
        get() = when {
            width < 130 -> WidgetShape.ADD
            height < 200 -> WidgetShape.ROW
            else -> WidgetShape.FULL
        }

    /** A row can be as low as 60 dp. What can be spent matters more than the bar, so that comes first. Larger letters need more room. */
    val hasRoomForDetails: Boolean get() = shape == WidgetShape.FULL || height >= 30 + 28 * fontScale
    val hasRoomForBar: Boolean get() = shape == WidgetShape.FULL || height >= 50 + 28 * fontScale

    /** Above and below the texts of a row. It leaves them what they need, so the distances between them are always the same. */
    fun space(withBar: Boolean): Int = ((height - if (withBar) 75 else 59) / 2).coerceAtLeast(2)

    companion object {
        /** Some launchers report nothing at first. */
        fun of(options: Bundle, fontScale: Float = 1f) = WidgetSize(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 250,
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 110,
            fontScale,
        )
    }
}

/**
 * One budget post, or this month's spending, on the home screen. If it is large, with a button to add a transaction.
 *
 * Android's plain widget classes are enough for this. Its library for widgets in Compose would bring several more
 * permissions and a background job system.
 */
@AndroidEntryPoint
class BudgetWidget : AppWidgetProvider() {
    @Inject lateinit var store: LedgerStore
    @Inject lateinit var lock: AppLock
    @Inject @AppScope lateinit var scope: CoroutineScope

    /** When a widget is added, and every few hours, because a new day changes what can be spent per day. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        scope.launch {
            try {
                store.addDueRepeats(LocalDate.now())
                draw(context, store.book.value!!, ids, lock.isOn.value)
            } finally {
                done.finish()
            }
        }
    }

    /** The user made it larger or smaller. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        onUpdate(context, manager, intArrayOf(id))

    override fun onDeleted(context: Context, ids: IntArray) =
        choices(context).edit { ids.forEach { remove(it.toString()) } }

    companion object {
        const val STORE = "widgets"

        /** Shows this month's spending instead of a budget post. */
        const val MONTH = 0L

        private fun choices(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

        fun choose(context: Context, widget: Int, budgetPostId: Long) =
            choices(context).edit(commit = true) { putLong(widget.toString(), budgetPostId) }

        fun drawAll(context: Context, book: Book, hidden: Boolean) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, BudgetWidget::class.java))
            if (ids.isNotEmpty()) draw(context, book, ids, hidden)
        }

        fun draw(context: Context, book: Book, ids: IntArray, hidden: Boolean) = ids.forEach { id ->
            val manager = AppWidgetManager.getInstance(context)
            val chosen = choices(context).getLong(id.toString(), -1)
            manager.updateAppWidget(id, views(context, book, chosen, LocalDate.now(), WidgetSize.of(manager.getAppWidgetOptions(id), context.resources.configuration.fontScale), hidden))
        }

        /**
         * [chosen] may be a post that was deleted, or none. Then it is the first active post, or else the month. With
         * [hidden] it says what it is about, but no amount, and nothing that lets anyone guess it.
         */
        fun views(from: Context, book: Book, chosen: Long, today: LocalDate, size: WidgetSize, hidden: Boolean = false): RemoteViews {
            val context = Language.localized(from)
            val views = RemoteViews(context.packageName, size.shape.layout)
            val content = content(context, book, chosen, today, hidden)
            // To what the widget is about. A single cell shows no budget, only the button.
            val budget = content.budget.takeIf { size.shape != WidgetShape.ADD }
            views.setOnClickPendingIntent(android.R.id.background, if (budget == null) open(context, Intent.ACTION_MAIN) else open(context, MainActivity.BUDGET, budget))
            if (size.shape != WidgetShape.ROW) views.setOnClickPendingIntent(R.id.widget_add, open(context, MainActivity.ADD))
            if (size.shape != WidgetShape.ADD) views.show(context, content, size)
            return views
        }

        /** What the widget says. [pace] is null if there is no limit to compare with, and [budget] if it isn't about one. */
        private class Content(val name: String, val amount: String, val details: String? = null, val pace: BudgetPace? = null, val dates: String? = null, val budget: Long? = null)

        private fun content(context: Context, book: Book, chosen: Long, today: LocalDate, hidden: Boolean): Content {
            if (book.settings == null) return Content(context.getString(R.string.app_name), context.getString(R.string.widget_empty))
            val main = Money.of(book)
            val post = when {
                chosen == MONTH -> null
                chosen in book.budgetPostNames -> chosen
                else -> book.ledger.budgets.find { it.periodOn(today) != null }?.id
            }
            if (hidden) return Content(book.budgetPostNames[post] ?: context.getString(R.string.widget_month), context.getString(R.string.widget_locked), context.getString(R.string.widget_locked_text), budget = post)
            if (post == null) {
                fun total(direction: Direction) =
                    main.format(book.sum { it.total(direction, Period.THIS_MONTH.range(today), book.countLoans) })
                return Content(
                    context.getString(R.string.widget_month), total(Direction.EXPENSE),
                    context.getString(R.string.widget_income, total(Direction.INCOME)),
                )
            }
            val name = book.budgetPostNames.getValue(post)
            val pace = book.budgetPace(post, today) ?: return Content(name, context.getString(R.string.budget_not_active), budget = post)
            val money = main.of(book.ledger.budgets.first { it.id == post }.currency)
            val perDay = pace.perDay(money.whole)
            return Content(
                name,
                if (pace.isOver) context.getString(R.string.over_by, money.format(-pace.left))
                else context.getString(R.string.left, money.format(pace.left)),
                if (perDay > 0) context.resources.getQuantityString(R.plurals.widget_per_day, pace.daysLeft, money.format(perDay), pace.daysLeft)
                else context.getString(R.string.spent_of, money.short(pace.spent), money.short(pace.limit)),
                pace,
                pace.period.short(context, today),
                post,
            )
        }

        private fun RemoteViews.show(context: Context, content: Content, size: WidgetSize) {
            val pace = content.pace
            val problem = pace?.isOver == true
            setTextViewText(R.id.widget_name, content.name)
            setTextViewText(R.id.widget_dates, content.dates.orEmpty())
            showIf(R.id.widget_dates, content.dates != null)
            setTextViewText(R.id.widget_amount, SpannableString(content.amount).apply {
                // The number is what is read, so that is bold, and the rest is smaller.
                val rest = content.amount.aroundNumber()
                rest.forEach { setSpan(RelativeSizeSpan(0.72f), it.first, it.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                val number = content.amount.indices.filter { at -> rest.none { at in it } }
                if (content.amount.any(Char::isDigit)) setSpan(StyleSpan(Typeface.BOLD), number.first(), number.last() + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            })
            setTextColor(R.id.widget_amount, context.getColor(if (problem) R.color.widget_danger else R.color.widget_ink))
            setTextViewText(R.id.widget_details, content.details.orEmpty())
            showIf(R.id.widget_details, content.details != null && size.hasRoomForDetails)
            if (size.shape == WidgetShape.ROW) {
                val density = context.resources.displayMetrics.density
                val space = (size.space(withBar = pace != null && size.hasRoomForBar) * density).toInt()
                val side = (18 * density).toInt()
                setViewPadding(android.R.id.background, side, space, side, space)
            }
            setTextViewText(R.id.widget_percent, pace?.let { context.getString(R.string.widget_percent, it.percent) }.orEmpty())
            setTextColor(R.id.widget_percent, context.getColor(if (problem) R.color.widget_danger else R.color.widget_accent))
            showIf(R.id.widget_percent, pace != null && (size.shape == WidgetShape.FULL || size.hasRoomForDetails))
            showIf(R.id.widget_bar, pace != null && size.hasRoomForBar)
            if (pace != null) setImageViewBitmap(R.id.widget_bar, bar(context, pace, size.width))
        }

        private fun RemoteViews.showIf(view: Int, visible: Boolean) = setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)

        /** The bar of the budget card, with today on it. Android has no widget view that can show both. */
        private fun bar(context: Context, pace: BudgetPace, widthDp: Int): Bitmap {
            val density = context.resources.displayMetrics.density
            val bitmap = createBitmap((widthDp.coerceIn(100, 600) * density).toInt(), (18 * density).toInt())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val top = 4 * density
            val bottom = 14 * density
            val round = 5 * density
            Canvas(bitmap).apply {
                paint.color = context.getColor(R.color.widget_quiet)
                drawRoundRect(0f, top, bitmap.width.toFloat(), bottom, round, round, paint)
                val used = bitmap.width * (pace.percent.coerceIn(0, 100) / 100f)
                paint.color = context.getColor(if (pace.isOver) R.color.widget_danger else R.color.widget_accent)
                if (used > 0) drawRoundRect(0f, top, used.coerceAtLeast(2 * round), bottom, round, round, paint)
                if (!pace.isRunning) return@apply
                paint.color = context.getColor(R.color.widget_ink)
                val x = bitmap.width * pace.elapsed
                drawRect(x - density, density, x + density, 17 * density, paint)
            }
            return bitmap
        }

        private fun open(context: Context, action: String, budget: Long? = null): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (budget != null) intent.putExtra(MainActivity.BUDGET_ID, budget)
            // The number tells the widgets of two budgets apart. Android ignores extras for that.
            return PendingIntent.getActivity(context, budget.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}
