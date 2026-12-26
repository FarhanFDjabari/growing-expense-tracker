package dev.djabari.growingexpensetracker.widget

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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

    private fun view(book: Book, chosen: Long, size: WidgetSize): View =
        BudgetWidget.views(context, book, chosen, today, size).apply(context, FrameLayout(context))

    /** What someone would read on the home screen. */
    private fun shown(book: Book, chosen: Long, size: WidgetSize = full): List<String> {
        val view = view(book, chosen, size)
        return listOf(R.id.widget_name, R.id.widget_percent, R.id.widget_amount, R.id.widget_details).mapNotNull { view.findViewById<TextView>(it) }
            .filter { it.visibility == View.VISIBLE && it.text.isNotEmpty() }.map { "${it.text}" }
    }

    private val full = WidgetSize(270, 220)

    @Test
    fun `shows the chosen post`() {
        assertEquals(listOf("Life", "80%", "$100.00 left", "$14.00 a day for 7 days"), shown(book, 1))
        assertEquals(listOf("Fun", "120%", "$2.00 over", "$12.00 of $10.00"), shown(book, 2))
        assertEquals(listOf("Ended", "Not active today"), shown(book, 3))
        assertEquals(listOf("Spent this month", "$412.00", "Income $0.00"), shown(book, BudgetWidget.MONTH))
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
        assertEquals(listOf("Life", "$100.00 left", "$14.00 a day for 7 days"), shown(book, 1, WidgetSize(270, 105)))
        assertEquals(listOf("Life", "$100.00 left"), shown(book, 1, WidgetSize(270, 60)))
        val small = WidgetSize(65, 105)
        assertEquals(emptyList(), shown(book, 1, small))
        // The button is always there.
        listOf(full, WidgetSize(270, 60), small).forEach { assertTrue(view(book, 1, it).findViewById<View>(R.id.widget_add).hasOnClickListeners()) }
        assertEquals(View.GONE, view(book, 1, WidgetSize(270, 60)).findViewById<View>(R.id.widget_bar).visibility)
        // A bar only where there is a limit.
        fun bar(chosen: Long) = view(book, chosen, full).findViewById<View>(R.id.widget_bar).visibility
        assertEquals(View.VISIBLE, bar(1))
        assertEquals(View.GONE, bar(BudgetWidget.MONTH))
        assertEquals(View.GONE, bar(3))
        // What a launcher says before it knows the size.
        assertEquals(WidgetShape.ROW, WidgetSize.of(Bundle()).shape)
    }
}
