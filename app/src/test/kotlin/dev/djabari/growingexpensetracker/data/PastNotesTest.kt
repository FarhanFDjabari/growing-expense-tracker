package dev.djabari.growingexpensetracker.data

import calculation.Direction
import calculation.Transaction
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PastNotesTest {
    private val day = LocalDate.parse("2026-12-27")
    private fun past(vararg all: Triple<Direction, Long?, String>) = PastNotes(
        all.mapIndexed { i, (direction, category, _) -> Transaction(i + 1L, 5, direction, 1, day, categoryId = category) },
        all.withIndex().associate { (i, it) -> i + 1L to Details(it.third) },
    )

    @Test
    fun `the newest one counts, in the same direction`() {
        val past = past(
            Triple(Direction.EXPENSE, 1L, "Lunch with Ana"), Triple(Direction.EXPENSE, 2L, "lunch with Ana!"), Triple(Direction.EXPENSE, null, "lunch with ana"),
            Triple(Direction.INCOME, 3L, "Lunch with Ana"), Triple(Direction.EXPENSE, 4L, "Haircut, 20"),
        )
        assertEquals(2, past.sameAs("LUNCH  with ana", Direction.EXPENSE))
        assertEquals(3, past.sameAs("lunch with ana", Direction.INCOME))
        assertNull(past.sameAs("lunch", Direction.EXPENSE))
        assertEquals(2, past.similarTo("big lunch", Direction.EXPENSE))
        // Of two words, the one used later.
        assertEquals(4, past.similarTo("lunch and haircut", Direction.EXPENSE))
        // Neither short words nor numbers say anything.
        listOf("", "with ana", "20", "dinner").forEach { assertNull(past.similarTo(it, Direction.EXPENSE), it) }
        assertNull(past.sameAs("", Direction.EXPENSE))
    }

    /** It is asked with every letter. Generous, because only the order of magnitude matters. */
    @Test
    fun `years of transactions don't slow typing down`() {
        val past = past(*Array(20_000) { Triple(Direction.EXPENSE, it % 20L, "Payment number $it at the market") })
        val start = System.nanoTime()
        repeat(1_000) { past.sameAs("lunch $it", Direction.EXPENSE) ?: past.similarTo("lunch market $it", Direction.EXPENSE) }
        val each = (System.nanoTime() - start) / 1_000_000.0 / 1_000
        assert(each < 1) { "$each ms for each letter" }
    }
}
