package dev.djabari.growingexpensetracker.spec

/** How many transactions the start screen shows if the history has them all. */
private const val SHORT_LIST = 5

/**
 * Without anything that another screen shows as well, so every tab has a purpose of its own. The AI is told the same, but
 * tends to keep a tab whose content it moved, and to fill it with something:
 *
 * - The same component on two screens stays where the user sees it first.
 * - A list of all kinds of transactions is the history. The start screen can have a short one, and other screens none.
 * - A screen that has nothing left goes away.
 *
 * [known] are the IDs from before a change. What moved keeps its old one, so it counts as moved and not as removed.
 */
fun InterfaceSpec.withoutRepeats(known: Set<String> = emptySet()): InterfaceSpec {
    val start = tabs.firstOrNull()?.screen ?: return this
    val icons = tabs.associate { it.screen to it.icon }
    val history = screens.filter { Feature.HISTORY.homeIn(it) != null }
        .minWithOrNull(compareBy({ icons[it.id] != TabIcon.HISTORY }, { it.id !in icons }, { it.components.size }))?.id
    val inOrder = tabs.mapNotNull { screen(it.screen) } + screens.filter { it.id !in icons }

    val seen = mutableMapOf<ComponentSpec, String>()
    // From the ID of what stays to the one it had before.
    val renamed = mutableMapOf<String, String>()
    val changed = inOrder.associate { screen ->
        screen.id to if (screen.form != null || screen.isPage) screen else {
            val kept = screen.components.mapNotNull { component ->
                val isHistory = component.isPlainList(icons[screen.id], screen) && history != null && screen.id != history
                when {
                    // Two that the user still has to choose an item for look the same, but won't be.
                    !component.type.showsData || component.items().values.any { it == ItemRef.AskUser } -> component
                    isHistory && screen.id != start -> null
                    // The user wants to see them at the start, but not all of them twice.
                    isHistory && component.limit == null && component.period == null -> component.copy(limit = SHORT_LIST)
                    else -> {
                        val first = seen.putIfAbsent(component.content(), component.id)
                        if (first != null && component.id in known && first !in known) renamed.putIfAbsent(first, component.id)
                        component.takeIf { first == null }
                    }
                }
            }
            screen.withOnly(if (kept.any { it.type == ComponentType.TRANSACTION_LIST }) kept else kept.filter { it.type != ComponentType.FILTER_BAR })
        }
    }
    val result = copy(screens = screens.map { changed.getValue(it.id) })
    if (result == this) return this
    return result.copy(
        tabs = tabs.map { it.fitting(changed.getValue(it.screen), before = screen(it.screen)!!) },
        screens = result.screens.map { screen -> screen.copy(components = screen.components.map { it.copy(id = renamed[it.id] ?: it.id) }) },
    )
}

/** What was moved away from a screen can leave it with a name that no longer fits. One that the AI changed is left alone. */
internal fun InterfaceSpec.withFittingNames(before: InterfaceSpec?): InterfaceSpec {
    if (before == null) return this
    val old = screens.associate { now ->
        val was = before.screen(now.id)
        val lost = was != null && was.form == null && was.title == now.title && now.components.size < was.components.size &&
            was.components.map { it.id }.containsAll(now.components.map { it.id })
        now.id to was?.takeIf { lost }
    }
    val named = screens.map { now -> old[now.id]?.withOnly(now.components) ?: now }
    return copy(tabs = tabs.map { tab -> old[tab.screen]?.let { was -> tab.fitting(named.first { it.id == tab.screen }, was) } ?: tab }, screens = named)
}

/** With one part left, the screen is about that, and its old name could promise what isn't there. */
internal fun ScreenSpec.withOnly(kept: List<ComponentSpec>): ScreenSpec {
    val label = kept.singleOrNull()?.label
    return if (kept.size < components.size && label != null) copy(title = label, components = kept) else copy(components = kept)
}

/** The same for its icon. */
internal fun TabSpec.fitting(now: ScreenSpec, before: ScreenSpec): TabSpec =
    if (now != before && now.components.singleOrNull()?.type == ComponentType.LOAN_SUMMARY) copy(icon = TabIcon.LOAN) else this

/** What the user recorded, not what they do with it. */
private val ComponentType.showsData: Boolean
    get() = !isField && this !in setOf(ComponentType.SECTION_HEADER, ComponentType.ACTION_BUTTON, ComponentType.FILTER_BAR, ComponentType.SETTING_SWITCH)

/** What it shows, whatever it is called. */
private fun ComponentSpec.content(): ComponentSpec = copy(
    id = "", label = null, opens = null,
    source = source.takeIf { it != ItemRef.All }, budget = budget.takeIf { it != ItemRef.All }, category = category.takeIf { it != ItemRef.All },
    status = status.takeIf { it != BillStatus.ALL },
    period = period.takeIf { type != ComponentType.TRANSACTION_LIST || it != Period.ALL_TIME },
)

/**
 * A list of transactions that isn't about anything. One of a certain period can have a reason, unless it is on a tab
 * whose icon is about something that isn't there.
 */
private fun ComponentSpec.isPlainList(icon: TabIcon?, on: ScreenSpec): Boolean {
    if (type != ComponentType.TRANSACTION_LIST || direction != null || kind != null || items().values.any { it != ItemRef.All }) return false
    val about = when (icon) {
        TabIcon.BUDGET -> setOf(ComponentType.BUDGET_CARD)
        TabIcon.WALLET -> setOf(ComponentType.SOURCE_LIST, ComponentType.NET_WORTH_CARD)
        TabIcon.CHART -> setOf(ComponentType.NET_WORTH_CHART, ComponentType.CATEGORY_CHART)
        TabIcon.BILL -> setOf(ComponentType.BILL_LIST)
        TabIcon.LOAN -> setOf(ComponentType.LOAN_SUMMARY)
        else -> null
    }
    return period == null || period == Period.ALL_TIME || (about != null && on.components.none { it.type in about })
}
