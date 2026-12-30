package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.Book
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What an assistant can do to a layout it doesn't know. */
class StepsTest {
    private fun layout(layout: ReadyLayout) = InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText())
    private val full = layout(ReadyLayout.FULL)
    private val basic = layout(ReadyLayout.BASIC)
    private fun InterfaceSpec.tabIds() = tabs.map { it.screen }
    private fun InterfaceSpec.ids(screen: String) = screen(screen)!!.components.map { it.id }
    private fun Step.spec() = assertIs<Step.Done>(this).spec.also {
        assertEquals(emptyList(), it.validate(Book()))
        assertEquals(it, it.tidied())
    }
    private fun Step.why() = assertIs<Step.Impossible>(this).why

    @Test
    fun `a part moves on its screen`() {
        assertEquals(listOf("next_bills", "net_worth", "month_total", "add_button", "recent"), full.showing(LayoutPart.BILLS, top = true).spec().ids("home"))
        assertEquals(listOf("month_total", "add_button", "next_bills", "recent", "net_worth"), full.showing(LayoutPart.NET_WORTH, top = false).spec().ids("home"))
        assertEquals(listOf("net_worth", "month_total", "recent", "add_button", "next_bills"), full.showing(LayoutPart.RECENT_TRANSACTIONS, below = LayoutPart.INCOME_AND_EXPENSES).spec().ids("home"))
        // The one for expenses and the one for income are two parts.
        assertEquals(listOf("spending_bars", "net_worth_line", "spending", "income_bars", "categories"), full.showing(LayoutPart.SPENDING_BY_CATEGORY, top = true).spec().ids("charts"))
    }

    @Test
    fun `a part moves to another screen, and an empty tab goes away`() {
        val spec = full.showing(LayoutPart.BUDGETS, LayoutScreen.START, top = true).spec()
        assertEquals(listOf("home", "history", "accounts", "charts"), spec.tabIds())
        assertEquals("all_budgets", spec.ids("home").first())
        // And back to a tab of its own.
        val back = spec.showing(LayoutPart.BUDGETS, LayoutScreen.BUDGETS).spec()
        assertEquals(TabSpec("budgets", TabIcon.BUDGET), back.tabs.last())
        assertEquals(listOf("all_budgets") to "Budgets", back.ids("budgets") to back.screen("budgets")!!.title)
        assertTrue("all_budgets" !in back.ids("home"))
        // What is left keeps a fitting name.
        assertEquals("Lent and borrowed", full.showing(LayoutPart.ACCOUNTS, LayoutScreen.START).spec().screen("accounts")!!.title)
    }

    @Test
    fun `a new part comes to the start, or where it was asked for`() {
        assertEquals(listOf("month_total", "add_button", "sources", "recent", "loans"), basic.showing(LayoutPart.LOANS).spec().ids("home"))
        // There, the accounts are at the start.
        assertEquals("net_worth", basic.showing(LayoutPart.NET_WORTH, LayoutScreen.ACCOUNTS, top = true).spec().ids("home").first())
        val bills = basic.showing(LayoutPart.BILLS, LayoutScreen.BILLS).spec()
        assertEquals(listOf("home", "bills"), bills.tabIds())
        assertEquals(null, bills.screen("bills")!!.components.single().limit)
        // That tab would be called Budgets.
        assertEquals(Step.Why.NO_SUCH_SCREEN, basic.showing(LayoutPart.BILLS, LayoutScreen.BUDGETS).why())
        // A tab for the history has all of it.
        assertTrue(basic.showing(LayoutPart.RECENT_TRANSACTIONS, LayoutScreen.HISTORY).spec().screen("history")!!.components.single().showsEverything)
    }

    @Test
    fun `a part goes away`() {
        assertEquals(listOf("net_worth", "month_total", "add_button", "recent"), full.hiding(LayoutPart.BILLS).spec().ids("home"))
        assertEquals(listOf("home", "history", "accounts", "charts"), full.hiding(LayoutPart.BUDGETS).spec().tabIds())
        assertEquals(Step.Same, basic.hiding(LayoutPart.BUDGETS))
        assertEquals(Step.Why.NOT_THERE, full.hiding(LayoutPart.BUDGETS, LayoutScreen.START).why())
    }

    @Test
    fun `a heading goes with what was below it`() {
        val heading = ComponentSpec("heading", ComponentType.SECTION_HEADER, label = "To pay")
        fun with(vararg at: Int) = full.copy(screens = full.screens.map { screen ->
            if (screen.id != "home") screen else screen.copy(components = screen.components.flatMapIndexed { i, it -> if (i in at) listOf(heading, it) else listOf(it) })
        })
        // Below it are the bills and the last transactions.
        assertTrue("heading" in with(3).hiding(LayoutPart.BILLS).spec().ids("home"))
        assertEquals(listOf("net_worth", "month_total", "add_button", "next_bills"), with(4).hiding(LayoutPart.RECENT_TRANSACTIONS).spec().ids("home"))
    }

    @Test
    fun `what can't be done says why`() {
        assertEquals(Step.Same, full.showing(LayoutPart.BUDGETS))
        assertEquals(Step.Same, full.showing(LayoutPart.NET_WORTH, top = true))
        assertEquals(Step.Why.NOT_THERE, basic.showing(LayoutPart.LOANS, below = LayoutPart.BUDGETS).why())
        assertEquals(Step.Why.NOT_THERE, full.showing(LayoutPart.LOANS, LayoutScreen.START, below = LayoutPart.BUDGETS).why())
        // All five tabs are in use, and the home screen has more than its bills.
        assertEquals(Step.Why.NO_ROOM_FOR_A_TAB, full.showing(LayoutPart.BILLS, LayoutScreen.BILLS).why())
        // Next to the history, the last ones are nothing new.
        assertEquals(Step.Why.DOES_NOT_FIT, full.hiding(LayoutPart.RECENT_TRANSACTIONS).spec().showing(LayoutPart.RECENT_TRANSACTIONS, LayoutScreen.HISTORY).why())
        // Two single budgets on two screens.
        val two = full.copy(screens = full.screens.map { screen ->
            if (screen.id != "home") screen else screen.copy(components = screen.components + ComponentSpec("one", ComponentType.BUDGET_CARD, budget = ItemRef.AskUser))
        })
        assertEquals(Step.Why.WHICH_SCREEN, two.hiding(LayoutPart.BUDGETS).why())
        assertEquals(two.ids("home") - "one", two.hiding(LayoutPart.BUDGETS, LayoutScreen.START).spec().ids("home"))
    }

    /** Whatever is asked, the layout stays valid, keeps its forms, and never has something twice. */
    @Test
    fun `every step on every layout leaves a valid one`() {
        val shows = { spec: InterfaceSpec ->
            LayoutPart.entries.flatMap { part ->
                (LayoutScreen.entries + null).flatMap { screen ->
                    listOf(null, true, false).map { spec.showing(part, screen, it) } + LayoutPart.entries.map { spec.showing(part, screen, below = it) } + spec.hiding(part, screen)
                }
            }
        }
        var done = 0
        ReadyLayout.entries.map(::layout).forEach { spec ->
            val next = shows(spec).filterIsInstance<Step.Done>().map { it.spec }.distinct()
            (next + next.filterIndexed { i, _ -> i % 9 == 0 }.flatMap { shows(it).filterIsInstance<Step.Done>().map { step -> step.spec } }.distinct()).forEach {
                assertEquals(emptyList(), it.validate(Book()), it.toJson())
                assertEquals(it, it.tidied())
                assertEquals(spec.screens.filter { screen -> screen.form != null }, it.screens.filter { screen -> screen.form != null })
                done++
            }
        }
        assertTrue(done > 1000, "$done")
    }
}
