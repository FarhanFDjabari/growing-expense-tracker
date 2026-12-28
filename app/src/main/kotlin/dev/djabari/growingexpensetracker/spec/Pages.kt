package dev.djabari.growingexpensetracker.spec

/**
 * What the user sees after tapping a budget. A page is a screen like any other, except that it is about one item, so it
 * can't be a tab and no button opens it. Its list of transactions is that of the item, and always at the end.
 */
val ScreenSpec.isPage: Boolean get() = form == null && components.any { it.type == ComponentType.BUDGET_PROGRESS }

/** The one budget it is about. Null for all that have no page of their own, and while the user still has to choose. */
private val ScreenSpec.pageItem: ItemRef? get() = components.first { it.type == ComponentType.BUDGET_PROGRESS }.budget

/** The parts of the page of this budget, from top to bottom. */
fun InterfaceSpec.pageOfBudget(id: Long): List<ComponentSpec> {
    val pages = screens.filter { it.isPage }
    val page = pages.find { it.pageItem == ItemRef.Item(Entity.BUDGET, id) } ?: pages.find { it.pageItem == null || it.pageItem == ItemRef.All }
    return page?.components ?: USUAL_BUDGET_PAGE
}

/** What a budget has if the interface doesn't say anything else. */
val USUAL_BUDGET_PAGE: List<ComponentSpec> =
    listOf(ComponentType.BUDGET_PROGRESS, ComponentType.BUDGET_SPENDING, ComponentType.BUDGET_CATEGORIES, ComponentType.BUDGET_PERIODS, ComponentType.TRANSACTION_LIST)
        .map { ComponentSpec(it.name.lowercase(), it) }

/**
 * What [page], which is new, leaves out of what its budgets show now. Without this, nobody would notice a part that the AI
 * forgot, because the page before was never in the interface.
 */
internal fun InterfaceSpec.leftOutBy(page: ScreenSpec): List<ComponentType> {
    val now = (page.pageItem as? ItemRef.Item)?.let { pageOfBudget(it.id) } ?: screens.find { it.isPage && (it.pageItem == null || it.pageItem == ItemRef.All) }?.components ?: USUAL_BUDGET_PAGE
    return now.map { it.type }.filter { it != ComponentType.SECTION_HEADER } - page.components.map { it.type }.toSet()
}

/** Without the pages of items that are [gone]. Such a page can't ask for another one, because nothing leads to it any more. */
internal fun InterfaceSpec.withoutPagesOf(gone: (ItemRef.Item) -> Boolean): InterfaceSpec =
    copy(screens = screens.filterNot { it.isPage && (it.pageItem as? ItemRef.Item)?.let(gone) == true })

/** What is wrong with a page. Rule 15 in SPEC_FORMAT.md. */
internal fun InterfaceSpec.problemsWithPages(): List<String> = buildList {
    val pages = screens.filter { it.isPage }
    pages.forEach { page ->
        val name = "Screen '${page.id}' is the page of a budget, because it has a budget_progress"
        if (tabs.any { it.screen == page.id }) add("$name. It opens when the user taps the budget, so it can't be a tab")
        screens.flatMap { it.components }.filter { it.opens == page.id }.forEach { add("$name. It opens when the user taps the budget, so '${it.id}' can't open it") }
        (page.components.map { it.type }.toSet() - PARTS - ComponentType.SECTION_HEADER).forEach {
            add("$name, so it can't contain ${it.name.lowercase()}, only ${PARTS.joinToString { part -> part.name.lowercase() }} and section_header")
        }
        // The list is about the budget already.
        page.components.filter { it.type == ComponentType.TRANSACTION_LIST && (it.given - Parameter.LABEL - Parameter.LIMIT).isNotEmpty() }.forEach {
            add("Component '${it.id}' (transaction_list) is on the page of a budget, so it can only have a label and a limit")
        }
        page.components.map { it.type }.filter { it in PARTS }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach { add("Screen '${page.id}' has ${it.name.lowercase()} more than once") }
    }
    pages.map { it.pageItem ?: ItemRef.All }.filter { it != ItemRef.AskUser }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach {
        add(if (it == ItemRef.All) "There is more than one page for all budgets" else "A budget has more than one page")
    }
    screens.filter { !it.isPage && it.form == null }.forEach { screen ->
        screen.components.filter { it.type.pageOf != null }.forEach { add("Component '${it.id}' (${it.type.name.lowercase()}) is a part of the page of a budget, but screen '${screen.id}' has no budget_progress") }
    }
}

private val PARTS = ComponentType.entries.filter { it.pageOf == Entity.BUDGET }.toSet() + ComponentType.TRANSACTION_LIST
