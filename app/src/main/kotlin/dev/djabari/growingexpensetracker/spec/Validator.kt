package dev.djabari.growingexpensetracker.spec

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Book

/**
 * Everything wrong with this spec, in words the AI can act on. Empty if it can be shown. The numbers are
 * those of the rules in SPEC_FORMAT.md. Rule 1, the shape, is mostly checked by [InterfaceSpec.parse].
 */
fun InterfaceSpec.validate(book: Book): List<String> = buildList {
    val ids = screens.map { it.id }

    // 1. The limits of the schema that parsing doesn't check.
    if (version != 1) add("version must be 1")
    if (tabs.size !in 1..5) add("There must be 1 to 5 tabs")
    if (screens.isEmpty()) add("There must be at least one screen")
    screens.filter { it.components.size !in 1..20 }.forEach { add("Screen '${it.id}' must have 1 to 20 components") }

    // 2. Unique IDs
    ids.repeated().forEach { add("Screen ID '$it' is used more than once") }
    screens.flatMap { it.components }.map { it.id }.repeated().forEach { add("Component ID '$it' is used more than once") }

    // 3. Links to existing screens
    tabs.filter { it.screen !in ids }.forEach { add("A tab points to screen '${it.screen}', which doesn't exist") }
    tabs.map { it.screen }.repeated().forEach { add("Screen '$it' has more than one tab") }
    screens.flatMap { it.components }.filter { it.opens != null && it.opens !in ids }.forEach {
        add("Component '${it.id}' opens screen '${it.opens}', which doesn't exist")
    }

    // 4. Every screen can be reached
    (ids - reachableScreens() - screens.filter { it.isPage }.map { it.id }.toSet()).forEach { add("Screen '$it' can't be reached from a tab") }

    // 14. Without a form for transactions, nothing could be recorded
    if (screens.none { it.form?.entity == Entity.TRANSACTION }) {
        add("The interface needs a form screen for a transaction, opened by an action_button or a tab. Otherwise the user can't record anything")
    }

    // 8. A heading without anything below it looks broken
    screens.filter { it.components.lastOrNull()?.type == ComponentType.SECTION_HEADER }.forEach {
        add("Screen '${it.id}' ends with the section_header '${it.components.last().id}'. Put what it is about below it, or leave it out")
    }

    // 15. A page is only opened by what it is about
    addAll(problemsWithPages())

    screens.forEach { screen ->
        screen.components.forEach { addAll(problemsWith(it, book)) }
        addAll(if (screen.form == null) problemsWithNormalScreen(screen) else problemsWithForm(screen, screen.form))
    }
}

internal fun InterfaceSpec.reachableScreens(): Set<String> {
    val reached = mutableSetOf<String>()
    val next = ArrayDeque(tabs.map { it.screen })
    while (next.isNotEmpty()) {
        val id = next.removeFirst()
        if (reached.add(id)) screen(id)?.components?.mapNotNullTo(next) { it.opens }
    }
    return reached
}

private fun problemsWith(component: ComponentSpec, book: Book): List<String> = buildList {
    val type = component.type
    val name = "Component '${component.id}' (${type.name.lowercase()})"

    // 1. The limits of the schema that parsing doesn't check.
    if (component.limit != null && component.limit !in 1..50) add("$name needs a limit from 1 to 50")
    if (component.filters?.isEmpty() == true) add("$name needs at least one filter")

    // 5. Only allowed parameters, and all required ones
    (component.given - type.parameters).forEach { add("$name doesn't have the parameter ${it.name.lowercase()}") }
    (type.required - component.given).forEach { add("$name needs the parameter ${it.name.lowercase()}") }

    // 12. Transfers have no categories to compare, and are neither income nor spending
    if (component.direction == Direction.TRANSFER && type in listOf(ComponentType.CATEGORY_CHART, ComponentType.INCOME_EXPENSE_SUMMARY)) {
        add("$name can't use the direction transfer")
    }

    // 13. Items exist
    component.items().filterNot { (parameter, item) -> item.existsIn(book, parameter) }.keys.forEach {
        add("$name points to a ${it.name.lowercase()} that doesn't exist. Use ask_user instead")
    }
}

private fun problemsWithNormalScreen(screen: ScreenSpec): List<String> = buildList {
    // 6. No fields outside a form
    screen.components.filter { it.type.isField }.forEach {
        add("Component '${it.id}' (${it.type.name.lowercase()}) is a form field, but screen '${screen.id}' isn't a form")
    }
    // 11. A filter bar controls the one list on its screen. On a page it is also about the amount and the chart
    if (screen.isPage) return@buildList
    val bars = screen.components.count { it.type == ComponentType.FILTER_BAR }
    if (bars > 1) add("Screen '${screen.id}' has more than one filter_bar")
    if (bars > 0 && screen.components.count { it.type == ComponentType.TRANSACTION_LIST } != 1) {
        add("Screen '${screen.id}' has a filter_bar, so it needs exactly one transaction_list")
    }
}

private fun problemsWithForm(screen: ScreenSpec, form: FormSpec): List<String> = buildList {
    val name = "Form '${screen.id}'"
    val entity = form.entity.name.lowercase()
    val types = screen.components.map { it.type }

    // 6. Only fields and headers in a form
    (types.toSet() - ComponentType.SECTION_HEADER).filterNot { it.isField }.forEach {
        add("$name can't contain ${it.name.lowercase()}, only fields and section_header")
    }

    // 7. The right fields, once each
    types.toSet().filter { it.isField && form.entity !in it.fieldOf }.forEach {
        add("$name saves a $entity, which has no ${it.name.lowercase()}")
    }
    types.filter { it.isField }.repeated().forEach { add("$name has ${it.name.lowercase()} more than once") }
    ComponentType.entries.filter { it.mustBeShown && form.entity in it.fieldOf && it !in types }.forEach {
        add("$name must show ${it.name.lowercase()}")
    }

    if (form.entity != Entity.TRANSACTION) {
        if (form.direction != null || form.kind != null) add("$name saves a $entity, so it can't have a direction or kind")
        return@buildList
    }

    // 9. The field that a fixed direction or kind needs
    val needed = listOfNotNull(
        ComponentType.DESTINATION_FIELD.takeIf { form.direction == Direction.TRANSFER },
        when (form.kind) {
            Kind.UPCOMING, Kind.SUBSCRIPTION -> ComponentType.DUE_DATE_FIELD
            Kind.REPEATING -> ComponentType.REPEAT_FIELD
            Kind.LENT, Kind.BORROWED -> ComponentType.PERSON_FIELD
            Kind.REPAYMENT -> ComponentType.LOAN_FIELD
            // It goes up or down, so the user has to be able to say which.
            Kind.CORRECTION -> ComponentType.DIRECTION_FIELD.takeIf { form.direction == null }
            Kind.DEFAULT, null -> null
        },
    )
    (needed - types.toSet()).forEach { add("$name needs ${it.name.lowercase()} for its fixed direction or kind") }

    // 10. Loans run one way. Without a fixed direction the app uses the right one
    if (form.kind != null && form.direction != null && !form.kind.fits(form.direction)) {
        add("$name can't combine the kind ${form.kind.name.lowercase()} with the direction ${form.direction.name.lowercase()}")
    }
    if (form.kind in listOf(Kind.LENT, Kind.BORROWED, Kind.REPAYMENT) && ComponentType.DIRECTION_FIELD in types) {
        add("$name can't show direction_field, because its fixed kind already decides the direction")
    }
}

/** Whether a transaction of this kind can have [direction]. */
fun Kind.fits(direction: Direction): Boolean = when (this) {
    Kind.LENT -> direction == Direction.EXPENSE
    Kind.BORROWED -> direction == Direction.INCOME
    Kind.REPAYMENT, Kind.CORRECTION -> direction != Direction.TRANSFER
    else -> true
}

private fun <T> List<T>.repeated(): Set<T> = groupingBy { it }.eachCount().filterValues { it > 1 }.keys
