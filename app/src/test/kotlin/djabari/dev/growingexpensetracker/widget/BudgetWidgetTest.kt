package djabari.dev.growingexpensetracker.widget

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetPost
import calculation.Change
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.Settings
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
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
                listOf(Source(1, 0)), emptyList(),
                listOf(BudgetPost(1, 50_000, june), BudgetPost(2, 1_000, june), BudgetPost(3, 1_000, june, end = june)),
                listOf(
                    Transaction(1, 40_000, Direction.EXPENSE, 1, today, budgetPostId = 1),
                    Transaction(2, 1_200, Direction.EXPENSE, 1, today, budgetPostId = 2),
                ),
            ) as Change.Accepted
            ).ledger,
        budgetPostNames = mapOf(1L to "Life", 2L to "Fun", 3L to "Ended"),
        settings = Settings("USD", 2),
    )

    /** What someone would see on the home screen. */
    private fun shown(book: Book, chosen: Long): List<String> {
        val view = BudgetWidget.views(context, book, chosen, today).apply(context, FrameLayout(context))
        val bar = listOf(R.id.widget_bar to "bar", R.id.widget_bar_over to "red bar").map { (id, name) -> view.findViewById<ProgressBar>(id) to name }
            .filter { (bar, _) -> bar.visibility == View.VISIBLE }.map { (bar, name) -> "$name ${bar.progress}" }
        return listOf(R.id.widget_name, R.id.widget_amount, R.id.widget_details).map { view.findViewById<TextView>(it) }
            .filter { it.visibility == View.VISIBLE }.map { "${it.text}" } + bar
    }

    @Test
    fun `shows the chosen post`() {
        assertEquals(listOf("Life", "$100.00 left", "$14.00 a day for 7 days", "bar 80"), shown(book, 1))
        assertEquals(listOf("Fun", "$2.00 over", "$12.00 of $10.00", "red bar 100"), shown(book, 2))
        assertEquals(listOf("Ended", "Not active today"), shown(book, 3))
        assertEquals(listOf("Spent this month", "$412.00"), shown(book, BudgetWidget.MONTH))
    }

    @Test
    fun `always has something to show`() {
        // Nothing chosen, or the chosen post was deleted.
        assertEquals("Life", shown(book, -1).first())
        assertEquals("Life", shown(book, 99).first())
        val withoutPosts = Book(settings = Settings("USD", 2))
        assertEquals(listOf("Spent this month", "$0.00"), shown(withoutPosts, 99))
        assertEquals(listOf("Expense Tracker", "Open the app to start"), shown(Book(), -1))
    }
}
