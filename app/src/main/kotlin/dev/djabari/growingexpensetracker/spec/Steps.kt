package dev.djabari.growingexpensetracker.spec

import calculation.Direction

/** What can be put on a screen or taken away in one small step, without knowing the rest of the layout. */
enum class LayoutPart(
    private val type: ComponentType,
    /** What it is like when it is new. */
    private val fresh: ComponentSpec = ComponentSpec("", type),
    /** Tells two parts of the same type apart. */
    private val isIt: (ComponentSpec) -> Boolean = { true },
) {
    NET_WORTH(ComponentType.NET_WORTH_CARD),
    INCOME_AND_EXPENSES(ComponentType.INCOME_EXPENSE_SUMMARY, ComponentSpec("", ComponentType.INCOME_EXPENSE_SUMMARY, period = Period.THIS_MONTH)),
    BUDGETS(ComponentType.BUDGET_CARD, ComponentSpec("", ComponentType.BUDGET_CARD, budget = ItemRef.All)),
    ACCOUNTS(ComponentType.SOURCE_LIST),
    /** With a limit, it leads to all of them. */
    BILLS(ComponentType.BILL_LIST, ComponentSpec("", ComponentType.BILL_LIST, limit = 3)),
    /** Not the history, which stays where it is. */
    RECENT_TRANSACTIONS(ComponentType.TRANSACTION_LIST, ComponentSpec("", ComponentType.TRANSACTION_LIST, limit = 5), { it.limit != null }),
    LOANS(ComponentType.LOAN_SUMMARY),
    NET_WORTH_CHART(ComponentType.NET_WORTH_CHART),
    SPENDING_SUMMARY(ComponentType.SPENDING_SUMMARY),
    SPENDING_BY_CATEGORY(
        ComponentType.CATEGORY_CHART, ComponentSpec("", ComponentType.CATEGORY_CHART, period = Period.THIS_MONTH, direction = Direction.EXPENSE), { it.direction != Direction.INCOME },
    ),
    INCOME_BY_CATEGORY(
        ComponentType.CATEGORY_CHART, ComponentSpec("", ComponentType.CATEGORY_CHART, period = Period.THIS_YEAR, direction = Direction.INCOME), { it.direction == Direction.INCOME },
    ),
    CATEGORIES(ComponentType.CATEGORY_LIST),
    ;

    fun isIn(component: ComponentSpec) = component.type == type && isIt(component)

    internal fun new(taken: Set<String>): ComponentSpec {
        val name = name.lowercase()
        return fresh.copy(id = generateSequence(1) { it + 1 }.map { if (it == 1) name else "${name}_$it" }.first { it !in taken })
    }
}

/** A screen by what it is for, because only the user knows its name. */
enum class LayoutScreen(
    internal val icon: TabIcon, internal val feature: Feature?,
    /** One of the words the app itself writes into a layout. */
    internal val title: String,
    /** What the screen is about. Any of them can be the first thing on it, and with only something else its name would be wrong. */
    internal val about: Set<LayoutPart>,
) {
    /** The first tab, whatever is on it. */
    START(TabIcon.HOME, null, "Home", emptySet()),
    HISTORY(TabIcon.HISTORY, Feature.HISTORY, "History", setOf(LayoutPart.RECENT_TRANSACTIONS)),
    BUDGETS(TabIcon.BUDGET, Feature.BUDGETS, "Budgets", setOf(LayoutPart.BUDGETS)),
    ACCOUNTS(TabIcon.WALLET, Feature.SOURCES, "Accounts", setOf(LayoutPart.ACCOUNTS, LayoutPart.NET_WORTH)),
    CHARTS(
        TabIcon.CHART, Feature.NET_WORTH, "Charts",
        setOf(LayoutPart.NET_WORTH_CHART, LayoutPart.SPENDING_SUMMARY, LayoutPart.SPENDING_BY_CATEGORY, LayoutPart.INCOME_BY_CATEGORY),
    ),
    BILLS(TabIcon.BILL, Feature.BILLS, "Bills", setOf(LayoutPart.BILLS)),
    LOANS(TabIcon.LOAN, Feature.LOANS, "Lent and borrowed", setOf(LayoutPart.LOANS)),
}

/** What became of a small step. */
sealed interface Step {
    data class Done(val spec: InterfaceSpec) : Step
    /** It was like that before. */
    data object Same : Step
    data class Impossible(val why: Why) : Step

    enum class Why {
        /** Nothing to take away or to put it below. */
        NOT_THERE,
        /** It is on more than one screen, and nobody said which is meant. */
        WHICH_SCREEN,
        NO_ROOM_FOR_A_TAB,
        /** The layout has no such screen, and what should go there isn't what it would be about. */
        NO_SUCH_SCREEN,
        /** Such as the last transactions next to all of them. */
        DOES_NOT_FIT,
    }
}

private const val MOST_TABS = 5

/** The screens with something to see, in the order of the tabs. */
private val InterfaceSpec.normal: List<ScreenSpec> get() = (tabs.mapNotNull { screen(it.screen) } + screens).distinct().filter { it.form == null && !it.isPage }

private fun InterfaceSpec.with(screen: String, change: (List<ComponentSpec>) -> List<ComponentSpec>) =
    copy(screens = screens.map { if (it.id == screen) it.copy(components = change(it.components)) else it })

/** The one that is meant by [place]. A tab with its icon counts first, then wherever that feature is. */
private fun InterfaceSpec.find(place: LayoutScreen, without: LayoutPart?): String? {
    val start = tabs.first().screen
    if (place == LayoutScreen.START) return start
    tabs.find { it.icon == place.icon && it.screen != start }?.let { return it.screen }
    // Not where it only is because of the part that is about to move.
    val rest = if (without == null) this else copy(screens = screens.map { screen -> screen.copy(components = screen.components.filterNot(without::isIn)) })
    return rest.homeOf(place.feature!!)?.id
}

/**
 * Shows [part] on a screen: it moves there if the layout has it already, and is new otherwise. Without [on], it stays on
 * its screen or comes to the start. If there is no such screen, what belongs there gets a new tab. [top] is null if nobody said where.
 */
fun InterfaceSpec.showing(part: LayoutPart, on: LayoutScreen? = null, top: Boolean? = null, below: LayoutPart? = null): Step {
    // Below itself is where it is.
    if (below == part) return showing(part, on, top)
    val now = normal.filter { screen -> screen.components.any(part::isIn) }
    if (below != null && on == null && normal.none { it.components.any(below::isIn) }) return Step.Impossible(Step.Why.NOT_THERE)
    val target = when {
        on != null -> find(on, part)
        below != null -> (now + normal).first { it.components.any(below::isIn) }.id
        else -> now.firstOrNull()?.id ?: tabs.first().screen
    }
    val from = now.find { it.id == target } ?: now.firstOrNull()
    val moved = from?.components?.filter(part::isIn) ?: listOf(part.new(screens.flatMap { it.components }.map { it.id }.toSet()))
    if (target == null) return if (part in on!!.about) onNewTab(on, moved, from) else Step.Impossible(Step.Why.NO_SUCH_SCREEN)
    // Nobody said that it should be somewhere else.
    if (from?.id == target && top == null && below == null) return Step.Same

    // The last ones next to all of them are nothing new.
    if (part == LayoutPart.RECENT_TRANSACTIONS && from?.id != target && Feature.HISTORY.homeIn(screen(target)!!) != null) return Step.Impossible(Step.Why.DOES_NOT_FIT)
    val old = screen(target)!!.components
    val rest = if (from?.id == target) old - moved.toSet() else old
    val at = when {
        below != null -> rest.indexOfLast(below::isIn).also { if (it < 0) return Step.Impossible(Step.Why.NOT_THERE) } + 1
        top == true -> 0
        else -> rest.size
    }
    val placed = rest.take(at) + moved + rest.drop(at)
    if (placed == old) return Step.Same
    val without = if (from == null || from.id == target) this else with(from.id) { it.withoutParts(moved) }
    return without.with(target) { placed }.finish(this)
}

/** Without [part] on one screen. The app still has everything it showed. */
fun InterfaceSpec.hiding(part: LayoutPart, on: LayoutScreen? = null): Step {
    val now = normal.filter { screen -> screen.components.any(part::isIn) }
    val screen = when {
        now.isEmpty() -> return Step.Same
        on != null -> now.find { it.id == find(on, null) } ?: return Step.Impossible(Step.Why.NOT_THERE)
        else -> now.singleOrNull() ?: return Step.Impossible(Step.Why.WHICH_SCREEN)
    }
    return with(screen.id) { it.withoutParts(it.filter(part::isIn)) }.finish(this)
}

private fun InterfaceSpec.onNewTab(place: LayoutScreen, parts: List<ComponentSpec>, from: ScreenSpec?): Step {
    // A tab of its own shows all of them.
    val all = parts.map { if (it.type == ComponentType.BILL_LIST || it.type == ComponentType.TRANSACTION_LIST) it.copy(limit = null) else it }
    val taken = screens.map { it.id }
    val id = generateSequence(1) { it + 1 }.map { place.name.lowercase() + if (it == 1) "" else "_$it" }.first { it !in taken }
    val without = if (from == null) this else with(from.id) { it.withoutParts(parts) }
    val result = without.copy(tabs = tabs + TabSpec(id, place.icon), screens = without.screens + ScreenSpec(id, place.title, null, all)).corrected(this)
    // Counted at the end, because the old tab may have become empty.
    if (result.tabs.size > MOST_TABS) return Step.Impossible(Step.Why.NO_ROOM_FOR_A_TAB)
    return if (result == this || result.screen(id) == null) Step.Impossible(Step.Why.DOES_NOT_FIT) else Step.Done(result)
}

/** A heading goes with the last thing below it. */
private fun List<ComponentSpec>.withoutParts(parts: List<ComponentSpec>): List<ComponentSpec> {
    val kept = filterIndexed { i, component ->
        val group = drop(i + 1).takeWhile { it.type != ComponentType.SECTION_HEADER }
        component.type != ComponentType.SECTION_HEADER || group.isEmpty() || !parts.containsAll(group)
    }
    return kept - parts.toSet()
}

/** By the same rules as a layout from the AI. */
private fun InterfaceSpec.finish(before: InterfaceSpec): Step = corrected(before).let { if (it == before) Step.Impossible(Step.Why.DOES_NOT_FIT) else Step.Done(it) }
