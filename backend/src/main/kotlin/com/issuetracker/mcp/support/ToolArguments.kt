package com.issuetracker.mcp.support

import java.util.UUID

/**
 * Typed, validating access to the raw argument map of a tool call.
 *
 * A tool call is external input, so every accessor fails loudly with a message that
 * names the offending argument. Those messages are returned to the calling agent,
 * which can correct the call and retry.
 */
class ToolArguments(private val values: Map<String, Any?>) {

    /** Distinguishes an omitted argument from one explicitly sent as `null`. */
    fun isPresent(name: String): Boolean = values.containsKey(name)

    fun uuid(name: String): UUID = optionalUuid(name) ?: missing(name)

    fun optionalUuid(name: String): UUID? {
        val raw = values[name] ?: return null
        val text = raw.toString()
        return runCatching { UUID.fromString(text) }
            .getOrElse { throw IllegalArgumentException("Argument '$name' must be a UUID, got '$text'") }
    }

    fun string(name: String): String = optionalString(name) ?: missing(name)

    fun optionalString(name: String): String? {
        val raw = values[name] ?: return null
        if (raw !is String) {
            throw IllegalArgumentException("Argument '$name' must be a string, got ${describe(raw)}")
        }
        return raw
    }

    fun requiredNonBlankString(name: String): String {
        val value = string(name)
        if (value.isBlank()) {
            throw IllegalArgumentException("Argument '$name' must not be blank")
        }
        return value
    }

    fun int(name: String): Int = optionalInt(name) ?: missing(name)

    fun optionalInt(name: String): Int? {
        val raw = values[name] ?: return null
        return when (raw) {
            is Int -> raw
            is Number -> {
                if (raw.toDouble() % 1.0 != 0.0) {
                    throw IllegalArgumentException("Argument '$name' must be a whole number, got $raw")
                }
                raw.toInt()
            }
            else -> throw IllegalArgumentException("Argument '$name' must be a number, got ${describe(raw)}")
        }
    }

    fun optionalBoolean(name: String): Boolean? {
        val raw = values[name] ?: return null
        if (raw !is Boolean) {
            throw IllegalArgumentException("Argument '$name' must be a boolean, got ${describe(raw)}")
        }
        return raw
    }

    fun optionalStringList(name: String): List<String>? {
        val raw = values[name] ?: return null
        if (raw !is List<*>) {
            throw IllegalArgumentException("Argument '$name' must be an array of strings, got ${describe(raw)}")
        }
        return raw.map { element ->
            element as? String
                ?: throw IllegalArgumentException("Argument '$name' must contain only strings")
        }
    }

    /** Resolves an enum argument case-insensitively and lists the valid values on failure. */
    fun <T : Enum<T>> optionalEnum(name: String, entries: Array<T>): T? {
        val raw = optionalString(name) ?: return null
        return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: throw IllegalArgumentException(
                "Argument '$name' must be one of ${entries.joinToString(", ") { it.name }}, got '$raw'"
            )
    }

    private fun missing(name: String): Nothing =
        throw IllegalArgumentException("Argument '$name' is required")

    private fun describe(value: Any): String = "${value::class.simpleName} ($value)"
}
