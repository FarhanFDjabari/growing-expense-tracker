package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.Book
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PagesTest {
    private val book = Book(sourceNames = mapOf(1L to "Bank", 2L to "Cash"), categoryNames = mapOf(5L to "Food"), budgetPostNames = mapOf(7L to "Life", 8L to "Trip"))
    private val budgets = InterfaceSpec.parse(File("src/main/assets/${ReadyLayout.BUDGETS.file}").readText())

    private fun page(id: String, vararg parts: ComponentType, of: ItemRef? = null) =
        ScreenSpec(id, id, null, parts.mapIndexed { i, type -> ComponentSpec("$id$i", type, budget = of.takeIf { type == ComponentType.BUDGET_PROGRESS }) })
    private fun with(vararg pages: ScreenSpec) = budgets.copy(screens = budgets.screens + pages)
    private fun InterfaceSpec.shown(budget: Long) = pageOf(Page.BUDGET, budget).map { it.type }
    private fun trip(vararg parts: ComponentType) = page("trip", *parts, of = ItemRef.Item(Entity.BUDGET, 8))

    private val progress = ComponentType.BUDGET_PROGRESS
    private val categories = ComponentType.BUDGET_CATEGORIES

    @Test
    fun `without a page the budget has the usual one`() {
        ReadyLayout.entries.map { InterfaceSpec.parse(File("src/main/assets/${it.file}").readText()) }.forEach { assertEquals(Page.BUDGET.usual, it.pageOf(Page.BUDGET, 7)) }
    }

    @Test
    fun `a budget has its own page, or else the one for all`() {
        val spec = with(page("all", categories, progress), trip(progress))
        assertEquals(emptyList(), spec.validate(book))
        assertEquals(listOf(categories, progress), spec.shown(7))
        assertEquals(listOf(progress), spec.shown(8))
        assertEquals(Page.BUDGET.usual.map { it.type }, with(trip(progress)).shown(7))
        assertEquals(spec, InterfaceSpec.parse(spec.toJson()))
        // Until the user has chosen the budget, the page is for none.
        val open = with(page("new", progress, of = ItemRef.AskUser))
        assertEquals(emptyList(), open.validate(book))
        assertEquals(Page.BUDGET.usual, open.pageOf(Page.BUDGET, 8))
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
        wrong("more than one page for every budget", with(page("all", progress), page("each", progress, of = ItemRef.All)))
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

    /** A page with the usual parts of [page], but only those that [keep] wants. */
    private fun of(page: Page, id: String, item: Long? = null, keep: (ComponentType) -> Boolean = { true }) = ScreenSpec(
        id, id, null,
        page.usual.filter { keep(it.type) }.map { part -> part.copy(id = "$id-${part.id}").let { if (part.type == page.head && item != null) it.withItem(page.item, ItemRef.Item(page.entity, item)) else it } },
    )

    @Test
    fun `each kind of item has a page, and they don't get in each other's way`() {
        val items = mapOf(Page.BUDGET to 7L, Page.SOURCE to 1L, Page.CATEGORY to 5L)
        // What the app has itself is a valid page, too.
        val all = with(*Page.entries.map { of(it, it.name.lowercase()) }.toTypedArray())
        assertEquals(emptyList(), all.validate(book))
        val both = with(*Page.entries.flatMap { listOf(of(it, "all-$it") { type -> type != ComponentType.TRANSACTION_LIST }, of(it, "one-$it", items[it]) { type -> type == it.head }) }.toTypedArray())
        assertEquals(emptyList(), both.validate(book))
        Page.entries.forEach { page ->
            assertEquals(listOf(page.head), both.pageOf(page, items[page]).map { it.type })
            assertEquals(page.usual.map { it.type } - ComponentType.TRANSACTION_LIST, both.pageOf(page, 99).map { it.type })
            assertEquals(page.usual, budgets.pageOf(page, items[page]))
            assertFalse(page.filters.any { it.name == page.name })
            assertEquals(page.usual.map { it.type } - page.head, budgets.leftOutBy(of(page, "new") { it == page.head }))
        }
        assertEquals(both, both.corrected(budgets))
        assertEquals(both, InterfaceSpec.parse(both.toJson()))
        assertFalse(both.screens.filter { it.isPage }.any { screen -> Feature.entries.any { it.homeIn(screen) != null } })
        // The parts of one aren't on another.
        val mixed = of(Page.SOURCE, "mixed").let { it.copy(components = it.components + ComponentSpec("m", ComponentType.CATEGORY_MONTHS)) }
        assertTrue(with(mixed).validate(book).any { "is the page of a source" in it && "it can't contain category_months" in it })
    }

    @Test
    fun `after merging two sources there is one page`() {
        val bank = ItemRef.Item(Entity.SOURCE, 1)
        val cash = ItemRef.Item(Entity.SOURCE, 2)
        val short = of(Page.SOURCE, "cash", 2) { it == ComponentType.SOURCE_BALANCE }
        // The page of the one that is left stays, or it gets the one of the other.
        assertEquals(with(of(Page.SOURCE, "bank", 1)), with(of(Page.SOURCE, "bank", 1), short).replacing(cash, bank))
        val moved = with(short).replacing(cash, bank)
        assertEquals(listOf(ComponentType.SOURCE_BALANCE), moved.pageOf(Page.SOURCE, 1).map { it.type })
        assertEquals(emptyList(), moved.validate(book.copy(sourceNames = mapOf(1L to "Bank"))))
        assertEquals(with(), with(short).withoutDeletedItems(book.copy(sourceNames = mapOf(1L to "Bank"))))
    }

    @Test
    fun `a new page says what it leaves out`() {
        fun left(new: InterfaceSpec, before: InterfaceSpec = budgets) = before.changesTo(new).filter { it.action == SpecChange.Action.REMOVED }.map { it.type }
        val usual = Page.BUDGET.usual.map { it.type }.toTypedArray()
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
