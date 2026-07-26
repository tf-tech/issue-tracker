package com.issuetracker.mcp.support

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToolArgumentsTest {

    private enum class Colour { RED, GREEN }

    @Test
    fun `should read a required uuid`() {
        val id = UUID.randomUUID()
        val arguments = ToolArguments(mapOf("boardId" to id.toString()))

        assertEquals(id, arguments.uuid("boardId"))
    }

    @Test
    fun `should reject a malformed uuid naming the argument`() {
        val arguments = ToolArguments(mapOf("boardId" to "not-a-uuid"))

        val exception = assertThrows<IllegalArgumentException> { arguments.uuid("boardId") }

        assertEquals("Argument 'boardId' must be a UUID, got 'not-a-uuid'", exception.message)
    }

    @Test
    fun `should reject a missing required argument`() {
        val arguments = ToolArguments(emptyMap())

        val exception = assertThrows<IllegalArgumentException> { arguments.uuid("boardId") }

        assertEquals("Argument 'boardId' is required", exception.message)
    }

    @Test
    fun `should distinguish an omitted argument from an explicit null`() {
        val omitted = ToolArguments(emptyMap())
        val explicitNull = ToolArguments(mapOf("backlogCategoryId" to null))

        assertFalse(omitted.isPresent("backlogCategoryId"))
        assertTrue(explicitNull.isPresent("backlogCategoryId"))
        assertNull(explicitNull.optionalUuid("backlogCategoryId"))
    }

    @Test
    fun `should reject a blank value where content is required`() {
        val arguments = ToolArguments(mapOf("title" to "   "))

        val exception = assertThrows<IllegalArgumentException> { arguments.requiredNonBlankString("title") }

        assertEquals("Argument 'title' must not be blank", exception.message)
    }

    @Test
    fun `should accept whole numbers sent as doubles`() {
        // JSON has no integer type, so clients may send 3 as 3.0.
        val arguments = ToolArguments(mapOf("position" to 3.0))

        assertEquals(3, arguments.int("position"))
    }

    @Test
    fun `should reject a fractional position`() {
        val arguments = ToolArguments(mapOf("position" to 2.5))

        val exception = assertThrows<IllegalArgumentException> { arguments.int("position") }

        assertEquals("Argument 'position' must be a whole number, got 2.5", exception.message)
    }

    @Test
    fun `should reject a non-numeric position`() {
        val arguments = ToolArguments(mapOf("position" to "first"))

        assertThrows<IllegalArgumentException> { arguments.int("position") }
    }

    @Test
    fun `should read a string list`() {
        val arguments = ToolArguments(mapOf("tags" to listOf("bug", "urgent")))

        assertEquals(listOf("bug", "urgent"), arguments.optionalStringList("tags"))
    }

    @Test
    fun `should reject a list holding non-strings`() {
        val arguments = ToolArguments(mapOf("tags" to listOf("bug", 42)))

        val exception = assertThrows<IllegalArgumentException> { arguments.optionalStringList("tags") }

        assertEquals("Argument 'tags' must contain only strings", exception.message)
    }

    @Test
    fun `should resolve an enum case-insensitively`() {
        val arguments = ToolArguments(mapOf("colour" to "green"))

        assertEquals(Colour.GREEN, arguments.optionalEnum("colour", Colour.entries.toTypedArray()))
    }

    @Test
    fun `should list the valid values when an enum does not match`() {
        val arguments = ToolArguments(mapOf("colour" to "mauve"))

        val exception = assertThrows<IllegalArgumentException> {
            arguments.optionalEnum("colour", Colour.entries.toTypedArray())
        }

        assertEquals("Argument 'colour' must be one of RED, GREEN, got 'mauve'", exception.message)
    }

    @Test
    fun `should return null for absent optional arguments`() {
        val arguments = ToolArguments(emptyMap())

        assertNull(arguments.optionalString("description"))
        assertNull(arguments.optionalInt("position"))
        assertNull(arguments.optionalBoolean("confirm"))
        assertNull(arguments.optionalStringList("tags"))
    }
}
