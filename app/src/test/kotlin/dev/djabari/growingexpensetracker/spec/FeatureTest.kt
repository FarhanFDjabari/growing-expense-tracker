package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.Book
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The same tap has to lead to the same thing, whatever the layout shows. */
class FeatureTest {
    private val record = ScreenSpec(
        "record", "Record", FormSpec(Entity.TRANSACTION), listOf(ComponentSpec("r1", ComponentType.AMOUNT_FIELD), ComponentSpec("r2", ComponentType.SOURCE_FIELD)),
    )

    private fun layout(vararg screens: Pair<String, List<ComponentSpec>>, tabs: List<String> = screens.map { it.first }) =
        InterfaceSpec(1, tabs.map { TabSpec(it, TabIcon.HOME) }, screens.map { ScreenSpec(it.first, it.first, null, it.second) } + record)

    private var ids = 0
    private fun part(type: ComponentType, limit: Int? = null, period: Period? = null, status: BillStatus? = null, category: ItemRef? = null) =
        ComponentSpec("c${ids++}", type, limit = limit, period = period, status = status, category = category)

    private fun InterfaceSpec.home(feature: Feature) = homeOf(feature)?.id

    @Test
    fun `the app has a complete screen for every feature, and it isn't only a part`() {
        Feature.entries.filter { it.part == null }.forEach {
            val own = ScreenSpec(it.name, "", null, it.components)
            assertNotNull(it.homeIn(own), it.name)
            assertEquals(emptyList(), it.components.mapNotNull(Feature::behind), it.name)
            assertEquals(emptyList(), InterfaceSpec(1, listOf(TabSpec(it.name, TabIcon.HOME), TabSpec("record", TabIcon.HOME)), listOf(own, record)).validate(Book()))
        }
    }

    @Test
    fun `a tab that shows all of it is its home, otherwise the app's own screen is`() {
        val card = part(ComponentType.NET_WORTH_CARD)
        val chart = part(ComponentType.NET_WORTH_CHART)
        assertEquals(Feature.NET_WORTH, Feature.behind(card))
        assertEquals("charts", layout("home" to listOf(card), "charts" to listOf(chart)).home(Feature.NET_WORTH))
        // Hidden by the layout, or never there.
        assertNull(layout("home" to listOf(card)).home(Feature.NET_WORTH))
        // A tab is better than a screen that a button opens, and a screen of its own better than one among many.
        val sources = part(ComponentType.SOURCE_LIST)
        val many = "home" to listOf(card, part(ComponentType.SOURCE_LIST), chart)
        assertEquals("accounts", layout(many, "accounts" to listOf(sources)).home(Feature.SOURCES))
        assertEquals("home", layout(many, "accounts" to listOf(sources), tabs = listOf("home")).home(Feature.SOURCES))
    }

    @Test
    fun `only the full list is the history`() {
        val recent = part(ComponentType.TRANSACTION_LIST, limit = 5)
        val food = part(ComponentType.TRANSACTION_LIST, category = ItemRef.Item(Entity.CATEGORY, 1))
        val month = part(ComponentType.TRANSACTION_LIST, period = Period.THIS_MONTH)
        val all = part(ComponentType.TRANSACTION_LIST, period = Period.ALL_TIME)
        listOf(recent, food, month).forEach {
            assertEquals(Feature.HISTORY, Feature.behind(it))
            assertNull(layout("home" to listOf(it)).home(Feature.HISTORY))
        }
        assertNull(Feature.behind(all))
        assertEquals("history", layout("home" to listOf(recent), "history" to listOf(all)).home(Feature.HISTORY))
        // It starts with this month, and its filters lead to the rest.
        val bar = ComponentSpec("f", ComponentType.FILTER_BAR, filters = listOf(FilterType.DATE))
        assertEquals("history", layout("home" to listOf(recent), "history" to listOf(bar, month)).home(Feature.HISTORY))
    }

    @Test
    fun `bills and sources lead on only if some are left out`() {
        assertNull(Feature.behind(part(ComponentType.BILL_LIST, status = BillStatus.ALL)))
        assertEquals(Feature.BILLS, Feature.behind(part(ComponentType.BILL_LIST, status = BillStatus.OVERDUE)))
        assertEquals(Feature.SOURCES, Feature.behind(part(ComponentType.SOURCE_LIST, limit = 3)))
        assertNull(Feature.behind(part(ComponentType.SOURCE_LIST)))
    }

    @Test
    fun `the ready-made layouts have a home for what they show in part`() {
        val full = InterfaceSpec.parse(File("src/main/assets/${ReadyLayout.FULL.file}").readText())
        assertEquals(listOf("history", "charts", null, "accounts", "budgets", "accounts", "charts"), Feature.entries.map { full.home(it) })
        // Bills have no tab there, because a bill is a transaction.
        val bills = full.whereIs(Feature.BILLS)
        assertEquals(listOf(Feature.HISTORY, "history", TransactionFilter(unpaid = true)), listOf(bills.feature, bills.screen?.id, bills.filter))
        // Even without a history, they lead to the app's own one.
        val basic = InterfaceSpec.parse(File("src/main/assets/${ReadyLayout.BASIC.file}").readText()).whereIs(Feature.BILLS)
        assertEquals(listOf(Feature.HISTORY, null, TransactionFilter(unpaid = true)), listOf(basic.feature, basic.screen?.id, basic.filter))
        // This one is about them.
        val only = InterfaceSpec.parse(File("src/main/assets/${ReadyLayout.BILLS.file}").readText()).whereIs(Feature.BILLS)
        assertEquals(listOf(Feature.BILLS, "home", null), listOf(only.feature, only.screen?.id, only.filter))
    }

    /** Nothing that was picked may be missing, and nothing else may be in the way. */
    @Test
    fun `the layout for every choice has exactly what was picked`() {
        val read = { layout: ReadyLayout -> InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText()) }
        val choices = (1 until (1 shl PICKS.size)).map { bits -> PICKS.filterIndexed { i, _ -> bits shr i and 1 == 1 }.toSet() }
        choices.forEach { picks ->
            val spec = layoutFor(picks, read = read)
            assertEquals(emptyList(), spec.validate(Book()), "$picks")
            assertEquals(spec, spec.tidied(), "$picks")
            val types = spec.screens.filter { it.form == null }.flatMap { it.components }.map { it.type }
            assertEquals(Feature.BILLS in picks, ComponentType.BILL_LIST in types, "$picks")
            listOf(Feature.BUDGETS, Feature.LOANS, Feature.NET_WORTH).forEach { assertEquals(it in picks, spec.home(it) != null, "$picks $it") }
            // The smallest layout has its accounts on the only screen.
            if (picks != setOf(Feature.HISTORY)) assertEquals(Feature.SOURCES in picks, spec.home(Feature.SOURCES) != null, "$picks")
            // A later change starts with the same choice. Records are always there, except in the layout for bills.
            assertEquals(if (picks == setOf(Feature.BILLS)) picks else picks + Feature.HISTORY, spec.picks(read), "$picks")
            assertEquals(spec, layoutFor(spec.picks(read), read = read), "$picks")
            assertEquals(spec.tabs.size, spec.tabs.map { it.icon }.toSet().size, "$picks")
        }
        assertEquals(read(ReadyLayout.FULL), layoutFor(PICKS.toSet(), read = read))
        val loans = layoutFor(setOf(Feature.HISTORY, Feature.LOANS), read = read)
        assertEquals(listOf("Home", "History", "Lent and borrowed"), loans.tabs.map { loans.screen(it.screen)!!.title })
    }

    /** Two tabs with the same purpose would leave the user wondering which one to use. */
    @Test
    fun `no ready-made layout shows the same thing in two places`() {
        ReadyLayout.entries.forEach { layout ->
            val spec = InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText())
            Feature.entries.forEach { feature -> assertEquals(1, maxOf(1, spec.screens.count { feature.homeIn(it) != null }), "$layout $feature") }
            // All bills and a history of everything would be such a pair.
            assertEquals(false, spec.home(Feature.BILLS) != null && spec.home(Feature.HISTORY) != null, "$layout")
            val shown = spec.screens.filter { it.form == null }.flatMap { it.components }.filter { it.type != ComponentType.ACTION_BUTTON }
            assertEquals(shown.size, shown.map { it.copy(id = "", label = null) }.toSet().size, "$layout")
        }
    }

    @Test
    fun `currencies are a choice of their own, whatever else is picked`() {
        val read = { layout: ReadyLayout -> InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText()) }
        listOf(setOf(Feature.HISTORY), setOf(Feature.BILLS), setOf(Feature.BUDGETS, Feature.SOURCES)).forEach { picks ->
            val single = layoutFor(picks, read = read)
            val several = layoutFor(picks, CurrencyMode.SEVERAL, read)
            assertEquals(CurrencyMode.SINGLE, single.currencies)
            assertEquals(single.copy(currencies = CurrencyMode.SEVERAL), several)
            assertEquals(single.picks(read), several.picks(read))
            assertEquals(listOf(SpecChange(SpecChange.Action.CHANGED, currencies = CurrencyMode.SEVERAL)), single.changesTo(several))
            // Nothing that tidies up a layout may lose it.
            assertEquals(several, InterfaceSpec.parse(several.toJson()).tidied().corrected(single))
        }
        // A layout from before there was a choice.
        assertEquals(CurrencyMode.SINGLE, InterfaceSpec.parse("""{"version":1,"tabs":[],"screens":[]}""").currencies)
        assertEquals(CurrencyMode.SEVERAL, InterfaceSpec.parse("""{"version":1,"currencies":"several","tabs":[],"screens":[]}""").currencies)
    }
}
