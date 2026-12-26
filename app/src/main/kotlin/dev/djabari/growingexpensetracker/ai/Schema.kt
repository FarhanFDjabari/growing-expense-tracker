package dev.djabari.growingexpensetracker.ai

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

// The parts of a JSON Schema, for the shape of an answer.

internal val Enum<*>.id get() = name.lowercase()

internal fun text(description: String? = null) = buildJsonObject {
    put("type", "string")
    describe(description)
}

internal fun orNull(text: JsonObject) = JsonObject(text + ("type" to buildJsonArray { add("string"); add("null") }))

internal fun enumOf(values: List<Enum<*>>) = buildJsonObject {
    put("type", "string")
    put("enum", buildJsonArray { values.forEach { add(it.id) } })
}

/** A list of [items]. */
internal fun itemsOf(items: JsonObject) = buildJsonObject {
    put("type", "array")
    put("items", items)
}

internal fun objectOf(
    vararg properties: Pair<String, JsonObject>,
    required: List<String> = properties.map { it.first },
    nullable: Boolean = false,
    description: String? = null,
) = buildJsonObject {
    if (nullable) put("type", buildJsonArray { add("object"); add("null") }) else put("type", "object")
    describe(description)
    put("additionalProperties", false)
    put("required", buildJsonArray { required.forEach { add(it) } })
    putJsonObject("properties") { properties.forEach { (name, schema) -> put(name, schema) } }
}

internal fun JsonObjectBuilder.describe(description: String?) {
    if (description != null) put("description", description)
}
