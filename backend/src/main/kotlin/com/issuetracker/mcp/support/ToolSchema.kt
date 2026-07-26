package com.issuetracker.mcp.support

import io.modelcontextprotocol.spec.McpSchema.JsonSchema

/**
 * Builds the JSON Schema that describes a tool's arguments.
 *
 * MCP clients use this schema to construct calls, so every property carries a
 * description: it is the only explanation an agent sees at call time.
 */
class ObjectSchemaBuilder {
    private val properties = linkedMapOf<String, Any>()
    private val requiredProperties = mutableListOf<String>()

    fun string(
        name: String,
        description: String,
        required: Boolean = false,
        allowedValues: List<String>? = null
    ) {
        val property = mutableMapOf<String, Any>("type" to "string", "description" to description)
        allowedValues?.let { property["enum"] = it }
        add(name, property, required)
    }

    /** A UUID-valued string. The `format` keyword lets clients validate before calling. */
    fun uuid(name: String, description: String, required: Boolean = false) {
        add(name, mapOf("type" to "string", "format" to "uuid", "description" to description), required)
    }

    /**
     * A UUID that may be sent explicitly as `null` to clear the reference.
     * The union type is what makes "unset this" expressible — an absent property
     * cannot be distinguished from an omitted one.
     */
    fun nullableUuid(name: String, description: String, required: Boolean = false) {
        add(name, mapOf("type" to listOf("string", "null"), "description" to description), required)
    }

    fun integer(name: String, description: String, required: Boolean = false, minimum: Int? = null) {
        val property = mutableMapOf<String, Any>("type" to "integer", "description" to description)
        minimum?.let { property["minimum"] = it }
        add(name, property, required)
    }

    fun boolean(name: String, description: String, required: Boolean = false) {
        add(name, mapOf("type" to "boolean", "description" to description), required)
    }

    fun stringArray(name: String, description: String, required: Boolean = false) {
        add(
            name,
            mapOf("type" to "array", "items" to mapOf("type" to "string"), "description" to description),
            required
        )
    }

    private fun add(name: String, property: Map<String, Any>, required: Boolean) {
        properties[name] = property
        if (required) {
            requiredProperties += name
        }
    }

    fun build(): JsonSchema = JsonSchema(
        "object",
        properties.toMap(),
        requiredProperties.toList(),
        false,
        null,
        null
    )
}

fun objectSchema(block: ObjectSchemaBuilder.() -> Unit): JsonSchema =
    ObjectSchemaBuilder().apply(block).build()

/** Schema for a tool that takes no arguments. */
fun emptySchema(): JsonSchema = objectSchema { }
