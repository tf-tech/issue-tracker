package com.issuetracker.mcp

import com.issuetracker.mcp.tools.BacklogCategoryTools
import com.issuetracker.mcp.tools.BoardTools
import com.issuetracker.mcp.tools.TaskTools
import com.issuetracker.service.BacklogCategoryService
import com.issuetracker.service.BoardService
import com.issuetracker.service.TaskService
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Guards the catalogue as a whole: names stay unique, every tool explains itself, and a
 * tool's advertised behaviour matches what it actually does.
 */
class McpToolRegistryTest {

    private val boardService: BoardService = mock()
    private val taskService: TaskService = mock()
    private val categoryService: BacklogCategoryService = mock()

    private val providers = listOf(
        BoardTools(
            boardService, taskService, categoryService,
            McpToolTestFixtures.toolFactory, McpToolTestFixtures.results, McpToolTestFixtures.destructiveGuard
        ),
        TaskTools(
            taskService,
            McpToolTestFixtures.toolFactory, McpToolTestFixtures.results, McpToolTestFixtures.destructiveGuard
        ),
        BacklogCategoryTools(
            categoryService, taskService,
            McpToolTestFixtures.toolFactory, McpToolTestFixtures.results, McpToolTestFixtures.destructiveGuard
        )
    )

    private val specifications = McpToolRegistry(providers).toolSpecifications()

    @Test
    fun `should publish every board task and category action`() {
        assertEquals(
            listOf(
                "create_backlog_category", "create_board", "create_task",
                "delete_backlog_category", "delete_board", "delete_task",
                "get_backlog_category", "get_board", "get_task",
                "list_backlog_categories", "list_boards", "list_tags", "list_tasks",
                "move_task", "search_tasks", "search_tasks_global",
                "update_backlog_category", "update_board", "update_task"
            ),
            specifications.map { it.tool().name() }.sorted()
        )
    }

    @Test
    fun `should describe every tool and its arguments`() {
        specifications.forEach { specification ->
            val tool = specification.tool()
            assertFalse(tool.description().isNullOrBlank(), "Tool '${tool.name()}' has no description")
            assertFalse(tool.title().isNullOrBlank(), "Tool '${tool.name()}' has no title")

            val properties = tool.inputSchema().properties().orEmpty()
            properties.forEach { (property, schema) ->
                val description = (schema as? Map<*, *>)?.get("description") as? String
                assertFalse(
                    description.isNullOrBlank(),
                    "Argument '$property' of '${tool.name()}' has no description"
                )
            }
        }
    }

    @Test
    fun `should mark reading tools as read-only`() {
        specifications
            .filter { it.tool().name().startsWith("list_") || it.tool().name().startsWith("get_") ||
                it.tool().name().startsWith("search_") }
            .forEach {
                val annotations = it.tool().annotations()
                assertTrue(annotations.readOnlyHint(), "'${it.tool().name()}' should be read-only")
                assertFalse(annotations.destructiveHint(), "'${it.tool().name()}' should not be destructive")
            }
    }

    @Test
    fun `should mark deleting tools as destructive and offer the confirm fallback`() {
        val deleteTools = specifications.filter { it.tool().name().startsWith("delete_") }

        assertEquals(3, deleteTools.size)
        deleteTools.forEach {
            val annotations = it.tool().annotations()
            assertTrue(annotations.destructiveHint(), "'${it.tool().name()}' should be destructive")
            assertFalse(annotations.readOnlyHint(), "'${it.tool().name()}' should not be read-only")
            assertTrue(
                it.tool().inputSchema().properties().containsKey("confirm"),
                "'${it.tool().name()}' should accept a confirm argument for clients without dialogs"
            )
        }
    }

    @Test
    fun `should mark creating tools as non-idempotent`() {
        specifications
            .filter { it.tool().name().startsWith("create_") }
            .forEach {
                assertFalse(
                    it.tool().annotations().idempotentHint(),
                    "'${it.tool().name()}' creates a new record on every call"
                )
            }
    }

    @Test
    fun `should reject duplicate tool names`() {
        val duplicated = listOf(providers[0], providers[0])

        val exception = assertThrows<IllegalArgumentException> {
            McpToolRegistry(duplicated).toolSpecifications()
        }

        assertTrue(exception.message!!.contains("delete_board"), exception.message!!)
    }

    @Test
    fun `should require an explicit board or task reference on every non-listing tool`() {
        val entryPoints = setOf("list_boards", "search_tasks_global")

        specifications
            .filterNot { it.tool().name() in entryPoints }
            .forEach { specification: AsyncToolSpecification ->
                val required = specification.tool().inputSchema().required().orEmpty()
                assertTrue(
                    required.isNotEmpty(),
                    "'${specification.tool().name()}' should require at least one identifier"
                )
            }
    }
}
