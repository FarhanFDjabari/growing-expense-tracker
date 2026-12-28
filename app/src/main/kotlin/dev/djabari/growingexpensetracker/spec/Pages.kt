package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.spec.ComponentType.BUDGET_CATEGORIES
import dev.djabari.growingexpensetracker.spec.ComponentType.BUDGET_PERIODS
import dev.djabari.growingexpensetracker.spec.ComponentType.BUDGET_PROGRESS
import dev.djabari.growingexpensetracker.spec.ComponentType.BUDGET_SPENDING
import dev.djabari.growingexpensetracker.spec.ComponentType.CATEGORY_MONTHS
import dev.djabari.growingexpensetracker.spec.ComponentType.CATEGORY_TOTAL
import dev.djabari.growingexpensetracker.spec.ComponentType.FILTER_BAR
import dev.djabari.growingexpensetracker.spec.ComponentType.SECTION_HEADER
import dev.djabari.growingexpensetracker.spec.ComponentType.SOURCE_ACTIONS
import dev.djabari.growingexpensetracker.spec.ComponentType.SOURCE_BALANCE
import dev.djabari.growingexpensetracker.spec.ComponentType.SOURCE_CHART
import dev.djabari.growingexpensetracker.spec.ComponentType.TRANSACTION_LIST

/**
 * What the user sees after tapping a budget, a source or a category. A page is a screen like any other, except that it is
 * about one item, so it can't be a tab and no button opens it. One part says what it is about: its [head].
 */
enum class Page(
    val entity: Entity,
    /** Makes a screen this page, and can name the one item it is for. */
    val head: ComponentType,
    val item: Parameter,
    /** What is on it if the interface says nothing else, from top to bottom. */
    usual: List<ComponentType>,
) {
    BUDGET(Entity.BUDGET, BUDGET_PROGRESS, Parameter.BUDGET, listOf(BUDGET_PROGRESS, BUDGET_SPENDING, BUDGET_CATEGORIES, BUDGET_PERIODS, TRANSACTION_LIST)),
    SOURCE(Entity.SOURCE, SOURCE_BALANCE, Parameter.SOURCE, listOf(SOURCE_BALANCE, SOURCE_ACTIONS, SOURCE_CHART, FILTER_BAR, TRANSACTION_LIST)),
    CATEGORY(Entity.CATEGORY, CATEGORY_TOTAL, Parameter.CATEGORY, listOf(CATEGORY_TOTAL, CATEGORY_MONTHS, FILTER_BAR, TRANSACTION_LIST)),
    ;

    /** The filters that make sense on it. All of its transactions are about the same item already. */
    val filters: List<FilterType> = Feature.FILTERS.filter { it.name != entity.name }

    val usual: List<ComponentSpec> = usual.map { ComponentSpec(it.name.lowercase(), it, filters = filters.takeIf { _ -> it == FILTER_BAR }) }

    /** Everything that can be on it, besides headings. */
    val parts: Set<ComponentType> = ComponentType.entries.filter { it.pageOf == entity }.toSet() + usual

    companion object {
        fun of(entity: Entity): Page? = entries.find { it.entity == entity }
    }
}

/** Which page this screen is. Null for any other screen. */
val ScreenSpec.page: Page? get() = if (form != null) null else Page.entries.find { page -> components.any { it.type == page.head } }

val ScreenSpec.isPage: Boolean get() = page != null

/** The one it is about. Null for all that have no page of their own, and while the user still has to choose. */
private val ScreenSpec.pageItem: ItemRef? get() = page?.let { page -> components.first { it.type == page.head }.items()[page.item] }?.takeIf { it != ItemRef.All }

/** The parts of the page of this item, from top to bottom. */
fun InterfaceSpec.pageOf(page: Page, id: Long?): List<ComponentSpec> {
    val pages = screens.filter { it.page == page }
    val screen = pages.find { id != null && it.pageItem == ItemRef.Item(page.entity, id) } ?: pages.find { it.pageItem == null }
    return screen?.components ?: page.usual
}

/**
 * What [new] leaves out of the page that its items have now. Without this, nobody would notice a part that the AI forgot,
 * because the page before was never in the interface.
 */
internal fun InterfaceSpec.leftOutBy(new: ScreenSpec): List<ComponentType> {
    val now = pageOf(new.page ?: return emptyList(), (new.pageItem as? ItemRef.Item)?.id)
    return now.map { it.type }.filter { it != SECTION_HEADER } - new.components.map { it.type }.toSet()
}

/** Without the pages of items that are [gone]. Such a page can't ask for another one, because nothing leads to it any more. */
internal fun InterfaceSpec.withoutPagesOf(gone: (ItemRef.Item) -> Boolean): InterfaceSpec =
    copy(screens = screens.filterNot { (it.pageItem as? ItemRef.Item)?.let(gone) == true })

/** Two items became one, which can only have one page. Its own stays. */
internal fun InterfaceSpec.withoutPageOf(merged: ItemRef.Item, into: ItemRef.Item): InterfaceSpec =
    if (screens.any { it.pageItem == into }) withoutPagesOf { it == merged } else this

/** What is wrong with a page. Rule 15 in SPEC_FORMAT.md. */
internal fun InterfaceSpec.problemsWithPages(): List<String> = buildList {
    screens.forEach { screen ->
        val page = screen.page
        if (page != null) addAll(problemsWith(screen, page))
        else if (screen.form == null) screen.components.filter { it.type.pageOf != null }.forEach { part ->
            val head = Page.of(part.type.pageOf!!)!!.head
            add("Component '${part.id}' (${part.type.id}) is a part of the page of a ${part.type.pageOf.name.lowercase()}, but screen '${screen.id}' has no ${head.id}")
        }
    }
    Page.entries.forEach { page ->
        val name = page.entity.name.lowercase()
        screens.filter { it.page == page && it.pageItem != ItemRef.AskUser }.groupBy { it.pageItem }.filterValues { it.size > 1 }.keys.forEach {
            add(if (it == null) "There is more than one page for every $name" else "A $name has more than one page")
        }
    }
}

private fun InterfaceSpec.problemsWith(screen: ScreenSpec, page: Page): List<String> = buildList {
    val about = page.entity.name.lowercase()
    val name = "Screen '${screen.id}' is the page of a $about, because it has a ${page.head.id}"
    if (tabs.any { it.screen == screen.id }) add("$name. It opens when the user taps the $about, so it can't be a tab")
    screens.flatMap { it.components }.filter { it.opens == screen.id }.forEach { add("$name. It opens when the user taps the $about, so '${it.id}' can't open it") }
    (screen.components.map { it.type }.toSet() - page.parts - SECTION_HEADER).forEach {
        add("$name, so it can't contain ${it.id}, only ${page.parts.joinToString { part -> part.id }} and section_header")
    }
    // The list is about the item already.
    screen.components.filter { it.type == TRANSACTION_LIST && (it.given - Parameter.LABEL - Parameter.LIMIT).isNotEmpty() }.forEach {
        add("Component '${it.id}' (transaction_list) is on the page of a $about, so it can only have a label and a limit")
    }
    screen.components.map { it.type }.filter { it in page.parts }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach { add("Screen '${screen.id}' has ${it.id} more than once") }
}

private val ComponentType.id get() = name.lowercase()
