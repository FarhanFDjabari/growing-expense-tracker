package dev.djabari.growingexpensetracker.spec

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Book
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/** One personal interface, as described in SPEC_FORMAT.md. Only [validate]d specs are ever shown or saved. */
@Serializable
data class InterfaceSpec(
    val version: Int, val tabs: List<TabSpec>, val screens: List<ScreenSpec>,
    @Serializable(CurrencyModeSerializer::class) val currencies: CurrencyMode = CurrencyMode.SINGLE,
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    fun screen(id: String): ScreenSpec? = screens.find { it.id == id }

    /** The user picked [item] for a parameter that was `ask_user`. */
    fun withItem(componentId: String, parameter: Parameter, item: ItemRef): InterfaceSpec =
        mapComponents { if (it.id == componentId) it.withItem(parameter, item) else it }

    /** Asks again for every item. For when the IDs belong to other items now. A page of its own goes with its item. */
    fun withoutItems(): InterfaceSpec = withoutPagesOf { true }.mapComponents { component ->
        component.items().filterValues { it is ItemRef.Item }.keys.fold(component) { result, parameter ->
            result.withItem(parameter, ItemRef.AskUser)
        }
    }

    /** Only titles and labels that are exactly one of the [words], because the app wrote those itself. */
    fun translated(words: Map<String, String>): InterfaceSpec = copy(
        screens = screens.map { screen ->
            screen.copy(title = words[screen.title] ?: screen.title, components = screen.components.map { it.copy(label = words[it.label] ?: it.label) })
        },
    )

    /** Points to [new] wherever it pointed to [old]. */
    fun replacing(old: ItemRef.Item, new: ItemRef.Item): InterfaceSpec = withoutPageOf(old, into = new).mapComponents { component ->
        component.items().filterValues { it == old }.keys.fold(component) { result, parameter -> result.withItem(parameter, new) }
    }

    /** Asks again for items that were deleted. */
    fun withoutDeletedItems(book: Book): InterfaceSpec = withoutPagesOf { it.id !in book.namesOf(it.type) }.mapComponents { component ->
        component.items().entries.fold(component) { result, (parameter, item) ->
            if (item.existsIn(book, parameter)) result else result.withItem(parameter, ItemRef.AskUser)
        }
    }

    /** What was saved by an earlier version, without parts that make no sense anymore. */
    fun tidied(): InterfaceSpec = withoutBudgetLists().withoutRepeats().withoutEmptyHeadings().withoutChosenLinks()

    /** A new layout from the AI, with only what makes sense. [before] is the one it changes. */
    fun corrected(before: InterfaceSpec?): InterfaceSpec =
        withoutRepeats(before?.screens?.flatMap { it.components }?.map { it.id }?.toSet().orEmpty()).withoutEmptyHeadings().withFittingNames(before)

    /**
     * Without links that a layout gave to components other than buttons, because the app decides where those lead. A
     * screen that only such a link opened gets a button, unless it has nothing that isn't on another screen as well.
     */
    private fun withoutChosenLinks(): InterfaceSpec {
        fun isChosen(component: ComponentSpec) = component.opens != null && component.type != ComponentType.ACTION_BUTTON
        if (screens.none { screen -> screen.components.any(::isChosen) }) return this
        var result = mapComponents { if (isChosen(it)) it.copy(opens = null) else it }
        // In the order of the screens. A screen that is kept can lead to further ones.
        val links = screens.flatMap { screen -> screen.components.filter(::isChosen).map { it.id to screen(it.opens!!) } }
        repeat(links.size) {
            val reached = result.reachableScreens()
            val (from, target) = links.firstOrNull { (from, target) ->
                target != null && target.id !in reached && result.isWorthKeeping(target, reached) &&
                    result.screens.any { screen -> screen.id in reached && screen.components.size < 20 && screen.components.any { it.id == from } }
            } ?: return@repeat
            val button = ComponentSpec("open_${target!!.id}", ComponentType.ACTION_BUTTON, label = target.title, opens = target.id)
            result = result.copy(
                screens = result.screens.map { screen -> screen.copy(components = screen.components.flatMap { if (it.id == from) listOf(it, button) else listOf(it) }) },
            )
        }
        val reached = result.reachableScreens()
        return result.copy(screens = result.screens.filter { it.id in reached || it.isPage })
    }

    /** Whether [target] has something that the [reached] screens don't. The app itself has forms for all but transactions. */
    private fun isWorthKeeping(target: ScreenSpec, reached: Set<String>): Boolean {
        if (target.form != null) return target.form.entity == Entity.TRANSACTION
        val shown = screens.filter { it.id in reached }.flatMap { it.components }.map { it.type }.toSet()
        return target.components.any { it.type !in shown && it.type != ComponentType.SECTION_HEADER && it.type != ComponentType.FILTER_BAR }
    }

    /**
     * Without lists of the transactions of a budget, because tapping the budget shows them. On a screen without budgets
     * the budget itself takes the place of its list.
     */
    private fun withoutBudgetLists(): InterfaceSpec {
        fun isBudgetList(component: ComponentSpec) = component.type == ComponentType.TRANSACTION_LIST && component.budget != null
        fun opened(id: String) = tabs.any { it.screen == id } || screens.any { screen -> screen.components.any { it.opens == id && !isBudgetList(it) } }
        return copy(
            screens = screens.map { screen ->
                fun has(type: ComponentType) = screen.components.any { it.type == type }
                screen.copy(
                    components = screen.components.mapNotNull { component ->
                        val plain = component.copy(budget = null)
                        when {
                            !isBudgetList(component) -> component
                            // The filter bar needs its list, and without the list its link would be the only way to a screen.
                            has(ComponentType.FILTER_BAR) || component.opens?.let(::opened) == false -> plain
                            has(ComponentType.BUDGET_CARD) -> null
                            component.budget == ItemRef.All -> plain
                            else -> ComponentSpec(component.id, ComponentType.BUDGET_CARD, component.label, budget = component.budget, opens = component.opens)
                        }
                    },
                )
            },
        )
    }

    /**
     * Without headings that have nothing below them. Earlier versions accepted those, even as the only thing on a screen.
     * On a settings screen the tools for the user's data take their place. Any other screen that is empty then goes away.
     */
    private fun withoutEmptyHeadings(): InterfaceSpec {
        val settings = tabs.filter { it.icon == TabIcon.SETTINGS }.map { it.screen }
        val tidy = screens.map { screen ->
            val kept = screen.components.dropLastWhile { it.type == ComponentType.SECTION_HEADER }
            val heading = screen.components.lastOrNull()?.takeIf { it.type == ComponentType.SECTION_HEADER }
            val fillsIn = heading != null && screen.id in settings && screen.form == null && kept.none { it.type == ComponentType.DATA_TOOLS }
            screen.copy(components = if (fillsIn) kept + heading.copy(type = ComponentType.DATA_TOOLS) else kept)
        }
        val gone = tidy.filter { it.components.isEmpty() }.map { it.id }
        if (gone.isEmpty()) return copy(screens = tidy)
        return copy(
            tabs = tabs.filter { it.screen !in gone },
            screens = tidy.filter { it.id !in gone }.map { screen ->
                screen.copy(
                    components = screen.components.filterNot { it.type == ComponentType.ACTION_BUTTON && it.opens in gone }
                        .map { if (it.opens in gone) it.copy(opens = null) else it },
                )
            },
        ).withoutEmptyHeadings()
    }

    private fun mapComponents(change: (ComponentSpec) -> ComponentSpec) =
        copy(screens = screens.map { it.copy(components = it.components.map(change)) })

    companion object {
        // Fields the format doesn't have are refused, so a mistake is never silently ignored.
        private val json = Json

        /** Throws [SerializationException] if [text] doesn't have the shape of a spec. */
        fun parse(text: String): InterfaceSpec = json.decodeFromString(serializer(), text)
    }
}

/** Whether the interface has anything to do with other currencies. It never decides what is recorded. */
enum class CurrencyMode {
    /** One for everything that is shown, and none to choose anywhere. */
    SINGLE,

    /** One for each source and budget, and totals in any of them. */
    SEVERAL,
}

@Serializable
data class TabSpec(val screen: String, @Serializable(TabIconSerializer::class) val icon: TabIcon)

/** The order of [components] is the order on screen. [form] is null for a normal screen. */
@Serializable
data class ScreenSpec(val id: String, val title: String, val form: FormSpec?, val components: List<ComponentSpec>)

/** What a form saves. A fixed [direction] or [kind] is only for transactions. */
@Serializable
data class FormSpec(
    @Serializable(EntitySerializer::class) val entity: Entity,
    @Serializable(DirectionSerializer::class) val direction: Direction? = null,
    @Serializable(KindSerializer::class) val kind: Kind? = null,
)

/** All components share these parameters. [ComponentType] says which ones each type allows. */
@Serializable
data class ComponentSpec(
    val id: String,
    @Serializable(ComponentTypeSerializer::class) val type: ComponentType,
    val label: String? = null,
    @Serializable(PeriodSerializer::class) val period: Period? = null,
    @Serializable(DirectionSerializer::class) val direction: Direction? = null,
    @Serializable(KindSerializer::class) val kind: Kind? = null,
    @Serializable(ItemRefSerializer::class) val source: ItemRef? = null,
    @Serializable(ItemRefSerializer::class) val budget: ItemRef? = null,
    @Serializable(ItemRefSerializer::class) val category: ItemRef? = null,
    @Serializable(BillStatusSerializer::class) val status: BillStatus? = null,
    val limit: Int? = null,
    val filters: List<@Serializable(FilterTypeSerializer::class) FilterType>? = null,
    @Serializable(SettingSerializer::class) val setting: Setting? = null,
    val opens: String? = null,
) {
    /** The parameters that were given a value. */
    val given: Set<Parameter>
        get() = Parameter.entries.filterTo(mutableSetOf()) {
            when (it) {
                Parameter.LABEL -> label
                Parameter.PERIOD -> period
                Parameter.DIRECTION -> direction
                Parameter.KIND -> kind
                Parameter.SOURCE -> source
                Parameter.BUDGET -> budget
                Parameter.CATEGORY -> category
                Parameter.STATUS -> status
                Parameter.LIMIT -> limit
                Parameter.FILTERS -> filters
                Parameter.SETTING -> setting
                Parameter.OPENS -> opens
            } != null
        }

    /** The parameters that point at the user's data. */
    fun items(): Map<Parameter, ItemRef> = buildMap {
        source?.let { put(Parameter.SOURCE, it) }
        budget?.let { put(Parameter.BUDGET, it) }
        category?.let { put(Parameter.CATEGORY, it) }
    }

    fun withItem(parameter: Parameter, item: ItemRef) = when (parameter) {
        Parameter.SOURCE -> copy(source = item)
        Parameter.BUDGET -> copy(budget = item)
        Parameter.CATEGORY -> copy(category = item)
        else -> error("$parameter doesn't point at an item")
    }
}

/** A source, budget post or category. Never a name, because the spec is sent to the AI. */
sealed interface ItemRef {
    data object All : ItemRef

    /** The user has to pick one on the device. */
    data object AskUser : ItemRef

    /** Written as budget_7. */
    data class Item(val type: Entity, val id: Long) : ItemRef

    fun existsIn(book: Book, parameter: Parameter): Boolean = when (this) {
        All, AskUser -> true
        is Item -> type == parameter.entity && id in book.namesOf(type)
    }
}

fun Book.namesOf(entity: Entity): Map<Long, String> = when (entity) {
    Entity.SOURCE -> sourceNames
    Entity.BUDGET -> budgetPostNames
    Entity.CATEGORY -> categoryNames
    Entity.TRANSACTION -> emptyMap()
}

internal object ItemRefSerializer : KSerializer<ItemRef> {
    override val descriptor = PrimitiveSerialDescriptor("ItemRef", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ItemRef) = encoder.encodeString(
        when (value) {
            ItemRef.All -> "all"
            ItemRef.AskUser -> "ask_user"
            is ItemRef.Item -> "${value.type.name.lowercase()}_${value.id}"
        },
    )

    override fun deserialize(decoder: Decoder): ItemRef = when (val text = decoder.decodeString()) {
        "all" -> ItemRef.All
        "ask_user" -> ItemRef.AskUser
        else -> {
            val type = Entity.entries.find { it.name.lowercase() == text.substringBefore('_') }
            val id = text.substringAfter('_', "").toLongOrNull()
            if (type == null || id == null) {
                throw SerializationException("'$text' is not all, ask_user or an ID such as budget_7")
            }
            ItemRef.Item(type, id)
        }
    }
}

/** Writes THIS_MONTH as this_month, so the calculation core's enums need no JSON annotations. */
internal open class LowercaseSerializer<T : Enum<T>>(private val values: List<T>) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(values.first().declaringJavaClass.simpleName, PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.name.lowercase())

    override fun deserialize(decoder: Decoder): T {
        val text = decoder.decodeString()
        return values.find { it.name.lowercase() == text }
            ?: throw SerializationException("'$text' is not one of ${values.joinToString { it.name.lowercase() }}")
    }
}

internal object TabIconSerializer : LowercaseSerializer<TabIcon>(TabIcon.entries)
internal object CurrencyModeSerializer : LowercaseSerializer<CurrencyMode>(CurrencyMode.entries)
internal object EntitySerializer : LowercaseSerializer<Entity>(Entity.entries)
internal object DirectionSerializer : LowercaseSerializer<Direction>(Direction.entries)
internal object KindSerializer : LowercaseSerializer<Kind>(Kind.entries)
internal object ComponentTypeSerializer : LowercaseSerializer<ComponentType>(ComponentType.entries)
internal object PeriodSerializer : LowercaseSerializer<Period>(Period.entries)
internal object BillStatusSerializer : LowercaseSerializer<BillStatus>(BillStatus.entries)
internal object FilterTypeSerializer : LowercaseSerializer<FilterType>(FilterType.entries)
internal object SettingSerializer : LowercaseSerializer<Setting>(Setting.entries)
