package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.Book
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PagesTest {
    private val book = Book(budgetPostNames = mapOf(7L to "Life", 8L to "Trip"))
    private val budgets = InterfaceSpec.parse(File("src/main/assets/${ReadyLayout.BUDGETS.file}").readText())

    private fun page(id: String, vararg parts: ComponentType, of: ItemRef? = null) =
        ScreenSpec(id, id, null, parts.mapIndexed { i, type -> ComponentSpec("$id$i", type, budget = of.takeIf { type == ComponentType.BUDGET_PROGRESS }) })
    private fun with(vararg pages: ScreenSpec) = budgets.copy(screens = budgets.screens + pages)
    private fun InterfaceSpec.shown(budget: Long) = pageOfBudget(budget).map { it.type }
    private fun trip(vararg parts: ComponentType) = page("trip", *parts, of = ItemRef.Item(Entity.BUDGET, 8))

    private val progress = ComponentType.BUDGET_PROGRESS
    private val categories = ComponentType.BUDGET_CATEGORIES

    @Test
    fun `without a page the budget has the usual one`() {
        ReadyLayout.entries.map { InterfaceSpec.parse(File("src/main/assets/${it.file}").readText()) }.forEach { assertEquals(USUAL_BUDGET_PAGE, it.pageOfBudget(7)) }
    }

    @Test
    fun `a budget has its own page, or else the one for all`() {
        val spec = with(page("all", categories, progress), trip(progress))
        assertEquals(emptyList(), spec.validate(book))
        assertEquals(listOf(categories, progress), spec.shown(7))
        assertEquals(listOf(progress), spec.shown(8))
        assertEquals(USUAL_BUDGET_PAGE.map { it.type }, with(trip(progress)).shown(7))
        assertEquals(spec, InterfaceSpec.parse(spec.toJson()))
        // Until the user has chosen the budget, the page is for none.
        val open = with(page("new", progress, of = ItemRef.AskUser))
        assertEquals(emptyList(), open.validate(book))
        assertEquals(USUAL_BUDGET_PAGE, open.pageOfBudget(8))
        assertEquals(listOf(progress), open.withItem("new0", Parameter.BUDGET, ItemRef.Item(Entity.BUDGET, 8)).shown(8))
    }

    @Test
    fun `a page is no screen of its own`() {
        fun wrong(expected: String, spec: InterfaceSpec) = assertTrue(spec.validate(book).any { expected in it }, "$expected: ${spec.validate(book)}")
        wrong("it can't be a tab", with(page("all", progress)).run { copy(tabs = tabs + TabSpec("all", TabIcon.BUDGET)) })
        val button = ComponentSpec("go", ComponentType.ACTION_BUTTON, label = "Go", opens = "all")
        wrong("so 'go' can't open it", with(page("all", progress)).run { copy(screens = screens.map { if (it.id == "home") it.copy(components = it.components + button) else it }) })
        wrong("it can't contain net_worth_card", with(page("all", progress, ComponentType.NET_WORTH_CARD)))
        val list = ComponentSpec("t", ComponentType.TRANSACTION_LIST, limit = 5, label = "Latest")
        fun withList(of: ComponentSpec) = with(page("all", progress).let { it.copy(components = it.components + of) })
        assertEquals(emptyList(), withList(list).validate(book))
        // It is about the budget already.
        wrong("it can only have a label and a limit", withList(list.copy(category = ItemRef.All)))
        wrong("has transaction_list more than once", with(page("all", progress, ComponentType.TRANSACTION_LIST, ComponentType.TRANSACTION_LIST)))
        wrong("has budget_periods more than once", with(page("all", progress, ComponentType.BUDGET_PERIODS, ComponentType.BUDGET_PERIODS)))
        wrong("more than one page for all budgets", with(page("all", progress), page("each", progress, of = ItemRef.All)))
        wrong("A budget has more than one page", with(trip(progress), page("other", progress, of = ItemRef.Item(Entity.BUDGET, 8))))
        wrong("has no budget_progress", budgets.run { copy(screens = screens.map { if (it.id == "home") it.copy(components = it.components + ComponentSpec("c", categories)) else it }) })
        wrong("points to a budget that doesn't exist", with(page("old", progress, of = ItemRef.Item(Entity.BUDGET, 99))))
    }

    @Test
    fun `the page of a deleted budget goes, and no other`() {
        val spec = with(page("all", categories, progress), trip(progress))
        val left = spec.withoutDeletedItems(book.copy(budgetPostNames = mapOf(7L to "Life")))
        assertEquals(with(page("all", categories, progress)), left)
        assertEquals(spec, spec.withoutDeletedItems(book))
        // In other data, the same ID could be any budget.
        assertNull(spec.withoutItems().screen("trip"))
        assertEquals(listOf(categories, progress), spec.withoutItems().shown(8))
    }

    @Test
    fun `what tidies up an interface leaves pages alone`() {
        val spec = with(page("all", progress, categories), trip(progress))
        assertEquals(spec, spec.tidied())
        assertEquals(spec, spec.corrected(budgets))
        // Its transactions are those of one budget, so it is no history.
        assertFalse(Feature.entries.any { it.homeIn(spec.screen("all")!!) != null })
    }

    @Test
    fun `a new page says what it leaves out`() {
        fun left(new: InterfaceSpec, before: InterfaceSpec = budgets) = before.changesTo(new).filter { it.action == SpecChange.Action.REMOVED }.map { it.type }
        val usual = USUAL_BUDGET_PAGE.map { it.type }.toTypedArray()
        assertEquals(emptyList(), left(with(page("all", *usual))))
        assertEquals(emptyList(), left(with(page("all", *usual.reversedArray()))))
        assertEquals(listOf<ComponentType?>(ComponentType.TRANSACTION_LIST), left(with(page("all", *usual.dropLast(1).toTypedArray()))))
        // Compared with what this budget shows now, also while it still has to be picked.
        val short = with(page("all", progress, categories))
        listOf(ItemRef.AskUser, ItemRef.Item(Entity.BUDGET, 8)).forEach { item ->
            assertEquals(listOf<ComponentType?>(categories), left(short.copy(screens = short.screens + page("one", progress, of = item)), short))
        }
    }
}
