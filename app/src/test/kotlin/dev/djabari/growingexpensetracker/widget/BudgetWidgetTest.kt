package dev.djabari.growingexpensetracker.widget

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.short
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BudgetWidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.parse("2026-06-24")
    private val june = LocalDate.parse("2026-06-01")

    private val book = Book(
        (
            Ledger.load(
                listOf(Source(1, 0, "USD")), emptyList(),
                listOf(
                    BudgetPost(1, 50_000, june, rule = CategoryRule.Chosen, currency = "USD"), BudgetPost(2, 1_000, june, rule = CategoryRule.Chosen, currency = "USD"), BudgetPost(3, 1_000, june, end = june, currency = "USD"),
                ),
                listOf(
                    Transaction(1, 40_000, Direction.EXPENSE, 1, today, budgetPostId = 1),
                    Transaction(2, 1_200, Direction.EXPENSE, 1, today, budgetPostId = 2),
                ),
            ) as Change.Accepted
            ).ledger,
        budgetPostNames = mapOf(1L to "Life", 2L to "Fun", 3L to "Ended"),
        settings = Settings("USD", 2),
    )

    private fun view(book: Book, chosen: Long, size: WidgetSize, hidden: Boolean = false): View =
        BudgetWidget.views(context, book, chosen, today, size, hidden).apply(context, FrameLayout(context))

    /** What someone would read on the home screen. */
    private fun shown(book: Book, chosen: Long, size: WidgetSize = full, hidden: Boolean = false): List<String> {
        val view = view(book, chosen, size, hidden)
        return listOf(R.id.widget_name, R.id.widget_dates, R.id.widget_percent, R.id.widget_amount, R.id.widget_details).mapNotNull { view.findViewById<TextView>(it) }
            .filter { it.visibility == View.VISIBLE && it.text.isNotEmpty() }.map { "${it.text}".plain() }
    }

    /** Android puts narrow spaces around the line between two dates. */
    private fun String.plain() = replace('\u2009', ' ')

    private val full = WidgetSize(270, 220)

    @Test
    fun `shows the chosen post`() {
        assertEquals(listOf("Life", "Jun 1 – 30", "80%", "$100.00 left", "$14.00 a day for 7 days"), shown(book, 1))
        assertEquals(listOf("Fun", "Jun 1 – 30", "120%", "$2.00 over", "$12.00 of $10.00"), shown(book, 2))
        assertEquals(listOf("Ended", "Not active today"), shown(book, 3))
        assertEquals(listOf("Spent this month", "$412.00", "Income $0.00"), shown(book, BudgetWidget.MONTH))
    }

    /** Neither an amount nor what gives it away, such as the bar, the percentage or a warning color. */
    @Test
    fun `with the lock on it says only what it is about`() {
        listOf(1L to "Life", 2L to "Fun", BudgetWidget.MONTH to "Spent this month").forEach { (chosen, name) ->
            assertEquals(listOf(name, "Locked", "Tap to open"), shown(book, chosen, hidden = true))
            val view = view(book, chosen, full, hidden = true)
            assertEquals(View.GONE, view.findViewById<View>(R.id.widget_bar).visibility)
            assertEquals(context.getColor(R.color.widget_ink), view.findViewById<TextView>(R.id.widget_amount).currentTextColor)
        }
    }

    @Test
    fun `always has something to show`() {
        // Nothing chosen, or the chosen post was deleted.
        assertEquals("Life", shown(book, -1).first())
        assertEquals("Life", shown(book, 99).first())
        val withoutPosts = Book(settings = Settings("USD", 2))
        assertEquals(listOf("Spent this month", "$0.00", "Income $0.00"), shown(withoutPosts, 99))
        assertEquals(listOf(context.getString(R.string.app_name), "Open the app to start"), shown(Book(), -1))
    }

    @Test
    fun `fits its size`() {
        // Also the lowest row says what can be spent, and when the period starts and ends.
        listOf(105, 78, 60).forEach {
            assertEquals(listOf("Life", "Jun 1 – 30", "80%", "$100.00 left", "$14.00 a day for 7 days"), shown(book, 1, WidgetSize(270, it)), "$it")
        }
        // Unless the user has chosen large letters.
        assertEquals(listOf("Life", "Jun 1 – 30", "$100.00 left"), shown(book, 1, WidgetSize(270, 60, fontScale = 1.5f)))
        val small = WidgetSize(65, 105)
        assertEquals(emptyList(), shown(book, 1, small))
        // The button has room in a large one, and is all there is in a single cell. A row needs the room for its texts.
        listOf(full, small).forEach { assertTrue(view(book, 1, it).findViewById<View>(R.id.widget_add).hasOnClickListeners()) }
        assertNull(view(book, 1, WidgetSize(270, 105)).findViewById<View>(R.id.widget_add))
        assertEquals(View.GONE, view(book, 1, WidgetSize(270, 60)).findViewById<View>(R.id.widget_bar).visibility)
        assertEquals(View.VISIBLE, view(book, 1, WidgetSize(270, 78)).findViewById<View>(R.id.widget_bar).visibility)
        // A bar only where there is a limit.
        fun bar(chosen: Long) = view(book, chosen, full).findViewById<View>(R.id.widget_bar).visibility
        assertEquals(View.VISIBLE, bar(1))
        assertEquals(View.GONE, bar(BudgetWidget.MONTH))
        assertEquals(View.GONE, bar(3))
        // What a launcher says before it knows the size.
        assertEquals(WidgetShape.ROW, WidgetSize.of(Bundle()).shape)
    }

    @Test
    fun `a tap opens what the widget shows`() {
        fun tapped(chosen: Long, size: WidgetSize = full, view: Int = android.R.id.background): Pair<String?, Long> {
            view(book, chosen, size).findViewById<View>(view).performClick()
            val intent = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
            return intent.action to intent.getLongExtra(MainActivity.BUDGET_ID, 0)
        }
        // Two widgets, each with its own budget.
        assertEquals(MainActivity.BUDGET to 1L, tapped(1))
        assertEquals(MainActivity.BUDGET to 2L, tapped(2, WidgetSize(270, 60)))
        assertEquals(MainActivity.BUDGET to 1L, tapped(1))
        // The one it shows, not the one that was deleted.
        assertEquals(MainActivity.BUDGET to 1L, tapped(99))
        assertEquals(MainActivity.ADD to 0L, tapped(1, view = R.id.widget_add))
        assertEquals(Intent.ACTION_MAIN to 0L, tapped(BudgetWidget.MONTH))
    }

    @Test
    fun `the dates have years only if they need them`() {
        fun dates(from: String, until: String) = DateRange(LocalDate.parse(from), LocalDate.parse(until).plusDays(1)).short(context, today).plain()
        assertEquals("Jun 1 – 30", dates("2026-06-01", "2026-06-30"))
        assertEquals("Jun 20 – Jul 3", dates("2026-06-20", "2026-07-03"))
        assertEquals("Dec 20 – Jan 5", dates("2026-12-20", "2027-01-05"))
        assertEquals("Jun 1, 2026 – Jun 1, 2027", dates("2026-06-01", "2027-06-01"))
        assertEquals("Jun 1 – 30, 2025", dates("2025-06-01", "2025-06-30"))
    }
}
