package dev.djabari.growingexpensetracker.spec

/** What a new user can choose from. [Feature.HISTORY] stands for everyday income and expenses. */
val PICKS: List<Feature> = listOf(Feature.HISTORY, Feature.BUDGETS, Feature.BILLS, Feature.LOANS, Feature.SOURCES, Feature.NET_WORTH)

/**
 * The layout for someone who needs exactly [picks], without asking the AI. The Full layout has every part once, so what
 * wasn't picked is taken out of it. The two smallest needs have a layout made for them.
 */
fun layoutFor(picks: Set<Feature>, currencies: CurrencyMode = CurrencyMode.SINGLE, read: (ReadyLayout) -> InterfaceSpec): InterfaceSpec = when (picks) {
    emptySet<Feature>(), setOf(Feature.HISTORY) -> read(ReadyLayout.BASIC)
    setOf(Feature.BILLS) -> read(ReadyLayout.BILLS)
    else -> read(ReadyLayout.FULL).withOnly(picks)
}.copy(currencies = currencies)

/** What someone with this layout would pick, so a change starts from what they have. */
fun InterfaceSpec.picks(read: (ReadyLayout) -> InterfaceSpec): Set<Feature> {
    // Its accounts are only there because there is room for them.
    if (copy(currencies = CurrencyMode.SINGLE) == read(ReadyLayout.BASIC)) return setOf(Feature.HISTORY)
    val types = screens.flatMap { it.components }.map { it.type }.toSet()
    return PICKS.filter { feature ->
        when (feature) {
            Feature.HISTORY -> ComponentType.TRANSACTION_LIST in types
            Feature.NET_WORTH -> ComponentType.NET_WORTH_CHART in types || ComponentType.CATEGORY_CHART in types
            else -> types.any { it.neededFor() == setOf(feature) }
        }
    }.toSet()
}

private fun InterfaceSpec.withOnly(picks: Set<Feature>): InterfaceSpec {
    val kept = screens.map { screen ->
        if (screen.form != null) return@map screen
        screen.withOnly(screen.components.filter { it.type.neededFor()?.any(picks::contains) != false })
    }.filter { it.components.isNotEmpty() }
    val left = kept.associateBy { it.id }
    return copy(
        tabs = tabs.filter { it.screen in left }.map { it.fitting(left.getValue(it.screen), before = screen(it.screen)!!) },
        screens = kept,
    )
}

/** Null for what everyone needs. */
private fun ComponentType.neededFor(): Set<Feature>? = when (this) {
    ComponentType.BUDGET_CARD -> setOf(Feature.BUDGETS)
    ComponentType.BILL_LIST -> setOf(Feature.BILLS)
    ComponentType.LOAN_SUMMARY -> setOf(Feature.LOANS)
    ComponentType.SOURCE_LIST -> setOf(Feature.SOURCES)
    ComponentType.NET_WORTH_CARD -> setOf(Feature.SOURCES, Feature.NET_WORTH)
    ComponentType.NET_WORTH_CHART, ComponentType.SPENDING_SUMMARY, ComponentType.CATEGORY_CHART, ComponentType.CATEGORY_LIST -> setOf(Feature.NET_WORTH)
    else -> null
}
