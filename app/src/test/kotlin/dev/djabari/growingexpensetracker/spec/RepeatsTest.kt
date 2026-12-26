package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.Book
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every tab has a purpose of its own, whatever the AI answers. */
class RepeatsTest {
    private fun layout(layout: ReadyLayout) = InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText())
    private val full = layout(ReadyLayout.FULL)

    private fun InterfaceSpec.with(id: String, change: (List<ComponentSpec>) -> List<ComponentSpec>) =
        copy(screens = screens.map { if (it.id == id) it.copy(components = change(it.components)) else it })
    private fun InterfaceSpec.titles() = tabs.map { screen(it.screen)!!.title }
    private fun InterfaceSpec.types(id: String) = screen(id)?.components?.map { it.type }
    private fun part(id: String, type: ComponentType) = ComponentSpec(id, type)
    private val list = part("filler", ComponentType.TRANSACTION_LIST)

    /** "I want to see budget posts and account in home", asked with the Full layout. */
    @Test
    fun `a tab whose content moved to the start goes away instead of being filled up`() {
        val budgets = full.screen("budgets")!!.components.single()
        val accounts = full.screen("accounts")!!.components.first()
        val moved = full.with("home") { it + budgets + accounts }.with("accounts") { it.drop(1) }
        listOf(
            list, list.copy(limit = 10), list.copy(label = "Budget transactions", period = Period.THIS_MONTH), list.copy(period = Period.ALL_TIME, limit = 5),
        ).forEach { filler ->
            val asked = moved.with("budgets") { listOf(filler) }
            // Valid, so nothing else would notice.
            assertEquals(emptyList(), asked.validate(Book()))
            val spec = asked.corrected(full)
            assertEquals(emptyList(), spec.validate(Book()), "$filler")
            // Only the loans are left there.
            assertEquals(listOf("Home", "History", "Lent and borrowed", "Charts"), spec.titles(), "$filler")
            assertEquals(TabIcon.LOAN, spec.tabs[2].icon)
            assertTrue(ComponentType.BUDGET_CARD in spec.types("home")!!)
            assertEquals(listOf(ComponentType.TRANSACTION_LIST), spec.types("history"))
            assertEquals(listOf(ComponentType.LOAN_SUMMARY), spec.types("accounts"))
            // What the user is told: it moved, and the tab is gone.
            val changes = full.changesTo(spec)
            assertEquals(listOf(SpecChange(SpecChange.Action.REMOVED, label = "Budgets")), changes.filter { it.action == SpecChange.Action.REMOVED })
            assertEquals(spec, spec.corrected(full))
            // A layout that was already saved like this is repaired when it is opened.
            assertEquals(spec.tabs.map { it.screen }, asked.tidied().tabs.map { it.screen })
            assertEquals(spec.screen("home"), asked.tidied().screen("home"))
        }
    }

    @Test
    fun `what is on two screens stays on the first, under the ID it had`() {
        val copied = full.with("home") {
            it + part("home_budgets", ComponentType.BUDGET_CARD).copy(label = "My budgets") + part("home_sources", ComponentType.SOURCE_LIST)
        }
        val spec = copied.corrected(full)
        assertEquals(emptyList(), spec.validate(Book()))
        assertNull(spec.screen("budgets"))
        // So it counts as moved. The rest of the tab stays, under the name of what is left.
        assertTrue(spec.screen("home")!!.components.map { it.id }.containsAll(listOf("all_budgets", "sources")))
        assertEquals(listOf("Home", "History", "Lent and borrowed", "Charts"), spec.titles())
        assertEquals(TabIcon.LOAN, spec.tabs[2].icon)
        assertEquals(emptyList(), full.changesTo(spec).filter { it.action == SpecChange.Action.REMOVED && it.type != null })
    }

    @Test
    fun `the start keeps a short list, and the history all of it`() {
        val spec = full.with("home") { all -> all.map { if (it.type == ComponentType.TRANSACTION_LIST) it.copy(limit = null) else it } }.corrected(full)
        assertEquals(5, spec.screen("home")!!.components.last().limit)
        assertEquals("history", spec.homeOf(Feature.HISTORY)?.id)
        // Without a history of its own, the start can have everything.
        val all = layout(ReadyLayout.BASIC).with("home") { parts -> parts.map { if (it.type == ComponentType.TRANSACTION_LIST) it.copy(limit = null) else it } }
        assertEquals(all, all.corrected(null))
    }

    @Test
    fun `a name that the AI chose stays`() {
        val renamed = full.with("accounts") { it.drop(1) }.let { all -> all.copy(screens = all.screens.map { if (it.id == "accounts") it.copy(title = "Debts") else it }) }
        assertEquals(renamed, renamed.corrected(full))
        // As long as more than one part is left, the old name still fits.
        val fewer = full.with("charts") { it.dropLast(1) }
        assertEquals(fewer, fewer.corrected(full))
    }

    @Test
    fun `what has a reason stays`() {
        val food = list.copy(category = ItemRef.AskUser)
        val income = list.copy(id = "income", direction = calculation.Direction.INCOME)
        val week = list.copy(id = "week", period = Period.LAST_7_DAYS)
        val asked = full.with("charts") { it + food + food.copy(id = "second") + income + week }
        // The week isn't about charts, but there are charts.
        assertEquals(asked, asked.corrected(full))
        ReadyLayout.entries.map(::layout).forEach { assertEquals(it, it.corrected(null)) }
    }
}
