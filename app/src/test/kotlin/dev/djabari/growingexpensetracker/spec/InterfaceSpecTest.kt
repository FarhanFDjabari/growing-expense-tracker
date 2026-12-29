package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.ui.field
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class InterfaceSpecTest {
    private val book = Book(sourceNames = mapOf(1L to "Bank"), budgetPostNames = mapOf(7L to "Life"))
    private val document = File("../SPEC_FORMAT.md").readText()
    private val jsonBlocks = Regex("```json\n(.*?)```", RegexOption.DOT_MATCHES_ALL).findAll(document)
        .map { Json.parseToJsonElement(it.groupValues[1]).jsonObject }.toList()

    private fun layout(layout: ReadyLayout) = InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText())

    @Test
    fun `every ready-made layout is valid without any data`() {
        ReadyLayout.entries.forEach { assertEquals(emptyList(), layout(it).validate(Book()), it.name) }
    }

    @Test
    fun `the ready-made layouts show every component, except what is in the app's settings anyway`() {
        val used = ReadyLayout.entries.flatMap { layout(it).screens }.flatMap { it.components }.map { it.type }.toSet()
        val other = setOf(ComponentType.SECTION_HEADER, ComponentType.FILTER_BAR, ComponentType.SETTING_SWITCH, ComponentType.DATA_TOOLS)
        assertEquals(other, ComponentType.entries.filter { !it.isField && it.pageOf == null && it !in used }.toSet())
    }

    @Test
    fun `the examples in the format document are valid`() {
        val specs = jsonBlocks.mapNotNull { it["spec"] }.filter { it != JsonNull }
        assertEquals(3, specs.size)
        specs.forEach { assertEquals(emptyList(), InterfaceSpec.parse(it.toString()).validate(book)) }
    }

    @Test
    fun `the schema in the format document names the same values as the catalog`() {
        // Only the interface. A transaction told in the chat has fewer kinds.
        val schema = (jsonBlocks.single { it["type"] != null }["properties"] as JsonObject).getValue("spec")
        fun find(element: JsonElement, name: String): List<Set<String>> = when (element) {
            is JsonObject -> element.flatMap { (key, value) ->
                val enum = ((value as? JsonObject)?.get("enum") ?: ((value as? JsonObject)?.get("items") as? JsonObject)?.get("enum"))
                (if (key == name && enum != null) listOf(enum.jsonArray.map { it.jsonPrimitive.content }.toSet()) else emptyList()) +
                    find(value, name)
            }
            is JsonArray -> element.flatMap { find(it, name) }
            else -> emptyList()
        }
        fun check(name: String, values: List<Enum<*>>) {
            val found = find(schema, name).filter { it != setOf("object") }
            assertTrue(found.isNotEmpty(), name)
            found.forEach { assertEquals(values.map { v -> v.name.lowercase() }.toSet(), it, name) }
        }
        check("type", ComponentType.entries)
        check("icon", TabIcon.entries)
        check("entity", Entity.entries)
        check("period", Period.entries)
        check("status", BillStatus.entries)
        check("filters", FilterType.entries)
        check("setting", Setting.entries)
        check("kind", calculation.Kind.entries)
        check("direction", calculation.Direction.entries)
    }

    @Test
    fun `every form field in the catalog has a field in the app`() {
        ComponentType.entries.filter { it.isField }.forEach { it.field() }
    }

    @Test
    fun `a spec is the same after saving`() {
        ReadyLayout.entries.map(::layout).forEach { assertEquals(it, InterfaceSpec.parse(it.toJson())) }
        val picked = spec(home = """{"id":"a","type":"budget_card","budget":"budget_7"}""")
        assertContains(picked.toJson(), "\"budget_7\"")
        assertEquals(picked, InterfaceSpec.parse(picked.toJson()))
    }

    @Test
    fun `the wrong shape is refused`() {
        fun refused(home: String) = assertFailsWith<SerializationException>(home) { spec(home) }
        refused("""{"id":"a","type":"weather_card"}""")
        refused("""{"id":"a","type":"net_worth_card","color":"red"}""")
        refused("""{"id":"a"}""")
        refused("""{"id":"a","type":"budget_card","budget":"Life"}""")
        refused("""{"id":"a","type":"transaction_list","period":"yesterday"}""")
        assertFailsWith<SerializationException> { InterfaceSpec.parse("not json") }
    }

    /** One case for each rule in SPEC_FORMAT.md: the smallest mistake, and a part of the message it gets. */
    @Test
    fun `every rule is checked`() {
        val card = """{"id":"a","type":"net_worth_card"}"""
        val amount = """{"id":"f1","type":"amount_field"}"""
        val source = """{"id":"f2","type":"source_field"}"""
        assertEquals(emptyList(), spec(card).validate(book))
        assertEquals(emptyList(), withForm("$amount,$source").validate(book))

        fun wrong(spec: InterfaceSpec, message: String) {
            val errors = spec.validate(book)
            assertEquals(1, errors.size, "$message: $errors")
            assertContains(errors.single(), message)
        }
        // 1
        wrong(spec(card).copy(version = 2), "version must be 1")
        wrong(spec(""), "1 to 20 components")
        wrong(spec("""{"id":"a","type":"source_list","limit":51}"""), "limit from 1 to 50")
        // 2
        wrong(spec("$card,$card"), "Component ID 'a' is used more than once")
        // 3
        wrong(spec("""{"id":"a","type":"action_button","label":"Go","opens":"nowhere"}"""), "opens screen 'nowhere'")
        wrong(spec("""{"id":"a","type":"net_worth_card","opens":"record"}"""), "doesn't have the parameter opens")
        wrong(spec(card).let { it.copy(tabs = it.tabs + it.tabs[0]) }, "more than one tab")
        // 4
        wrong(spec(card).let { it.copy(screens = it.screens + it.screens[0].copy(id = "lost", components = spec(card.replace("\"a\"", "\"b\"")).screens[0].components)) }, "'lost' can't be reached")
        // 5
        wrong(spec("""{"id":"a","type":"net_worth_card","period":"this_month"}"""), "doesn't have the parameter period")
        wrong(spec("""{"id":"b","type":"section_header"},$card"""), "needs the parameter label")
        // 6
        wrong(spec(amount), "is a form field")
        wrong(withForm("""$amount,$source,{"id":"x","type":"net_worth_chart"}"""), "can't contain net_worth_chart")
        // 7
        wrong(withForm(amount), "must show source_field")
        wrong(withForm("""$amount,$source,{"id":"x","type":"name_field"}"""), "has no name_field")
        wrong(withForm("""$amount,$source,{"id":"x","type":"amount_field"}"""), "amount_field more than once")
        wrong(withForm("""{"id":"x","type":"name_field"}""", """{"entity":"category","kind":"lent"}"""), "can't have a direction or kind")
        // 9
        wrong(withForm("$amount,$source", """{"entity":"transaction","direction":"transfer"}"""), "needs destination_field")
        wrong(withForm("$amount,$source", """{"entity":"transaction","kind":"subscription"}"""), "needs due_date_field")
        wrong(withForm("$amount,$source", """{"entity":"transaction","kind":"repeating"}"""), "needs repeat_field")
        wrong(withForm("$amount,$source", """{"entity":"transaction","kind":"lent"}"""), "needs person_field")
        wrong(withForm("$amount,$source", """{"entity":"transaction","kind":"repayment"}"""), "needs loan_field")
        // 10
        val person = """{"id":"f3","type":"person_field"}"""
        wrong(withForm("$amount,$source,$person", """{"entity":"transaction","kind":"lent","direction":"income"}"""), "can't combine")
        wrong(withForm("""$amount,$source,$person,{"id":"x","type":"direction_field"}""", """{"entity":"transaction","kind":"lent"}"""), "can't show direction_field")
        // 11
        val bar = """{"id":"b","type":"filter_bar","filters":["date"]}"""
        wrong(spec(bar), "exactly one transaction_list")
        wrong(spec("""$bar,{"id":"c","type":"filter_bar","filters":["kind"]},{"id":"d","type":"transaction_list"}"""), "more than one filter_bar")
        // 12
        wrong(spec("""{"id":"a","type":"category_chart","direction":"transfer"}"""), "can't use the direction transfer")
        // 13
        wrong(spec("""{"id":"a","type":"budget_card","budget":"budget_8"}"""), "doesn't exist. Use ask_user")
        wrong(spec("""{"id":"a","type":"budget_card","budget":"source_1"}"""), "doesn't exist. Use ask_user")
        assertEquals(emptyList(), spec("""{"id":"a","type":"budget_card","budget":"budget_7"}""").validate(book))
        // 14
        wrong(spec(card).let { it.copy(tabs = it.tabs.take(1), screens = it.screens.take(1)) }, "can't record anything")
        // 8
        wrong(spec("""{"id":"a","type":"section_header","label":"Data"}"""), "ends with the section_header 'a'")
        wrong(withForm("""$amount,$source,{"id":"x","type":"section_header","label":"More"}"""), "ends with the section_header 'x'")
    }

    @Test
    fun `a deleted item is asked for again, and a picked one is filled in`() {
        val asking = spec("""{"id":"a","type":"budget_card","budget":"ask_user"}""")
        val picked = asking.withItem("a", Parameter.BUDGET, ItemRef.Item(Entity.BUDGET, 7))
        assertEquals(picked, picked.withoutDeletedItems(book))
        assertEquals(asking, picked.withoutDeletedItems(Book()))
    }

    @Test
    fun `a merged item is pointed to by its new ID`() {
        val spec = spec("""{"id":"a","type":"transaction_list","source":"source_1"},{"id":"b","type":"transaction_list","source":"source_3"}""")
        val merged = spec.replacing(ItemRef.Item(Entity.SOURCE, 1), ItemRef.Item(Entity.SOURCE, 2))
        assertEquals(listOf(2L, 3L), merged.screens[0].components.map { (it.source as ItemRef.Item).id })
    }

    @Test
    fun `a saved screen with only a heading gets something below it, or goes away`() {
        val heading = """{"id":"a","type":"section_header","label":"Data Management"}"""
        val tools = """{"id":"a","type":"data_tools","label":"Data Management"}"""
        val card = """{"id":"n","type":"net_worth_card"}"""
        fun settings(home: String) = spec(home).let { it.copy(tabs = listOf(it.tabs[0].copy(icon = TabIcon.SETTINGS), it.tabs[1])) }
        assertEquals(settings(tools), settings(heading).tidied())
        assertEquals(settings("$card,$tools"), settings("$card,$heading").tidied())
        assertEquals(spec(card), spec("$card,$heading").tidied())

        // Not a settings screen, so the tab and whatever opens it go, too.
        val both = spec(heading).let { it.copy(tabs = it.tabs.reversed()) }
        assertEquals(listOf("record"), both.tidied().screens.map { it.id })
        val button = """{"id":"b","type":"action_button","label":"Open","opens":"empty"}"""
        val linked = """{"id":"n","type":"net_worth_card","opens":"empty"}"""
        val empty = spec(heading).screens[0].copy(id = "empty")
        fun opening(home: String) = spec(home).let { it.copy(screens = it.screens + empty) }
        assertEquals(spec(card), opening("$linked,$button").tidied())
        assertEquals(emptyList(), opening("$linked,$button").tidied().validate(book))
        ReadyLayout.entries.map(::layout).forEach { assertEquals(it, it.tidied()) }
    }

    @Test
    fun `a list for one budget makes way for the budget itself`() {
        val card = """{"id":"b","type":"budget_card"}"""
        fun list(more: String) = """{"id":"l","type":"transaction_list","label":"Life",$more}"""
        assertEquals(spec(card), spec("$card,${list("\"budget\":\"budget_7\"")}").tidied())
        assertEquals(spec(card), spec("$card,${list("\"budget\":\"ask_user\"")}").tidied())
        // Nothing else on the screen is about budgets.
        assertEquals(spec("""{"id":"l","type":"budget_card","label":"Life","budget":"budget_7"}"""), spec(list("\"budget\":\"budget_7\"")).tidied())
        assertEquals(spec(list("\"limit\":5")), spec(list("\"limit\":5,\"budget\":\"all\"")).tidied())
        // The filter bar needs it, and here it is the only way to a screen.
        val bar = """{"id":"f","type":"filter_bar","filters":["date"]}"""
        assertEquals(spec("$card,$bar,${list("\"limit\":5")}"), spec("$card,$bar,${list("\"limit\":5,\"budget\":\"budget_7\"")}").tidied())
        val only = spec("$card,${list("\"budget\":\"budget_7\",\"opens\":\"record\"")}").let { it.copy(tabs = it.tabs.take(1)) }
        assertEquals(emptyList(), only.tidied().validate(book))
        assertTrue(spec(list("\"budget\":\"budget_7\"")).validate(book).single().contains("doesn't have the parameter budget"))
    }

    /** Interfaces from before the app decided where components lead. */
    @Test
    fun `links of components are dropped, and nothing is lost with them`() {
        fun screen(id: String, components: String, form: String = "null") = """{"id":"$id","title":"$id","form":$form,"components":[$components]}"""
        fun old(vararg screens: String, tabs: List<String>) = InterfaceSpec.parse(
            """{"version":1,"tabs":[${tabs.joinToString(",") { """{"screen":"$it","icon":"home"}""" }}],"screens":[${screens.joinToString(",")}]}""",
        )
        val card = """{"id":"n","type":"net_worth_card","opens":"detail"}"""
        val charts = screen("charts", """{"id":"c","type":"net_worth_chart"}""")
        val fields = """{"id":"b1","type":"amount_field"},{"id":"b2","type":"source_field"}"""
        val name = """{"id":"s1","type":"name_field"}"""
        val record = Json.parseToJsonElement(RECORD).toString()

        // The chart is in a tab already, so a second screen with it goes away. So does a form the app has itself.
        val twice = old(
            screen("home", """$card,{"id":"s","type":"source_list","opens":"add_source"}"""), charts, screen("detail", """{"id":"d","type":"net_worth_chart"}"""),
            screen("add_source", name, """{"entity":"source"}"""), record, tabs = listOf("home", "charts", "record"),
        ).tidied()
        assertEquals(listOf("home", "charts", "record"), twice.screens.map { it.id })
        assertEquals(emptyList(), twice.validate(book))

        // Here it is the only one, and a form with fewer fields was made for the user.
        val once = old(
            screen("home", """$card,{"id":"l","type":"bill_list","opens":"add_bill"}"""), screen("detail", """{"id":"d","type":"net_worth_chart","opens":"more"}"""),
            screen("more", """{"id":"m","type":"category_chart"}"""), screen("add_bill", fields, """{"entity":"transaction"}"""), record, tabs = listOf("home", "record"),
        ).tidied()
        assertEquals(emptyList(), once.validate(book))
        assertEquals(listOf("home", "detail", "more", "add_bill", "record"), once.screens.map { it.id })
        assertEquals(listOf("n", "open_detail", "l", "open_add_bill"), once.screen("home")!!.components.map { it.id })
        assertEquals("more", once.screen("detail")!!.components.last().opens)
        assertEquals(once, once.tidied())
    }

    private fun spec(home: String) = InterfaceSpec.parse(
        """{"version":1,"tabs":[{"screen":"home","icon":"home"},{"screen":"record","icon":"wallet"}],
            "screens":[{"id":"home","title":"Home","form":null,"components":[$home]},$RECORD]}""",
    )

    private fun withForm(fields: String, form: String = """{"entity":"transaction"}""") = InterfaceSpec.parse(
        """{"version":1,"tabs":[{"screen":"form","icon":"home"},{"screen":"record","icon":"wallet"}],
            "screens":[{"id":"form","title":"Add","form":$form,"components":[$fields]},$RECORD]}""",
    )

    private companion object {
        /** The transaction form every interface needs. */
        const val RECORD = """{"id":"record","title":"Record","form":{"entity":"transaction"},"components":[
            {"id":"record_amount","type":"amount_field"},{"id":"record_source","type":"source_field"}]}"""
    }
}
