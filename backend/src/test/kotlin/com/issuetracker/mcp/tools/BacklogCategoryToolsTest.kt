package com.issuetracker.mcp.tools

import com.issuetracker.domain.TaskStatus
import com.issuetracker.dto.BacklogCategoryResponse
import com.issuetracker.dto.CreateBacklogCategoryRequest
import com.issuetracker.dto.TaskResponse
import com.issuetracker.dto.UpdateBacklogCategoryRequest
import com.issuetracker.mcp.McpToolTestFixtures
import com.issuetracker.mcp.byName
import com.issuetracker.mcp.callTool
import com.issuetracker.mcp.failed
import com.issuetracker.mcp.text
import com.issuetracker.service.BacklogCategoryService
import com.issuetracker.service.TaskService
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BacklogCategoryToolsTest {

    private val categoryService: BacklogCategoryService = mock()
    private val taskService: TaskService = mock()

    private val tools = BacklogCategoryTools(
        categoryService,
        taskService,
        McpToolTestFixtures.toolFactory,
        McpToolTestFixtures.results,
        McpToolTestFixtures.destructiveGuard
    ).tools()

    private val boardId = UUID.randomUUID()
    private val categoryId = UUID.randomUUID()

    private fun category(name: String = "Ideas") =
        BacklogCategoryResponse(categoryId, boardId, name, 0, Instant.now(), Instant.now())

    private fun task(backlogCategoryId: UUID?) = TaskResponse(
        UUID.randomUUID(), boardId, "Task", "", TaskStatus.BACKLOG, 0,
        emptyList(), backlogCategoryId, Instant.now(), Instant.now()
    )

    @Test
    fun `should expose exactly the five backlog category tools`() {
        assertEquals(
            listOf(
                "list_backlog_categories", "get_backlog_category", "create_backlog_category",
                "update_backlog_category", "delete_backlog_category"
            ),
            tools.map { it.tool().name() }
        )
    }

    @Test
    fun `should list categories of a board`() {
        whenever(categoryService.getCategoriesByBoard(boardId)).thenReturn(flowOf(category()))

        val result = tools.byName("list_backlog_categories")
            .callTool(mapOf("boardId" to boardId.toString()))

        assertFalse(result.failed)
        assertTrue(result.text.contains("\"name\":\"Ideas\""))
    }

    @Test
    fun `should report an unknown category as a tool error`(): Unit = runBlocking {
        whenever(categoryService.getCategoryById(categoryId)).thenReturn(null)

        val result = tools.byName("get_backlog_category")
            .callTool(mapOf("categoryId" to categoryId.toString()))

        assertTrue(result.failed)
        assertTrue(result.text.contains(categoryId.toString()))
    }

    @Test
    fun `should create a category defaulting to position zero`(): Unit = runBlocking {
        whenever(categoryService.createCategory(eq(boardId), any())).thenReturn(category())

        val result = tools.byName("create_backlog_category")
            .callTool(mapOf("boardId" to boardId.toString(), "name" to "Ideas"))

        assertFalse(result.failed)
        verify(categoryService).createCategory(boardId, CreateBacklogCategoryRequest("Ideas", 0))
    }

    @Test
    fun `should update only the fields that were sent`(): Unit = runBlocking {
        whenever(categoryService.updateCategory(eq(categoryId), any())).thenReturn(category("Later"))

        val result = tools.byName("update_backlog_category")
            .callTool(mapOf("categoryId" to categoryId.toString(), "name" to "Later"))

        assertFalse(result.failed)
        verify(categoryService).updateCategory(categoryId, UpdateBacklogCategoryRequest("Later", null))
    }

    @Test
    fun `should report an unknown category when updating`(): Unit = runBlocking {
        whenever(categoryService.updateCategory(eq(categoryId), any())).thenReturn(null)

        val result = tools.byName("update_backlog_category")
            .callTool(mapOf("categoryId" to categoryId.toString(), "name" to "Later"))

        assertTrue(result.failed)
    }

    @Test
    fun `should tell the user how many tasks lose their category before deleting`(): Unit = runBlocking {
        whenever(categoryService.getCategoryById(categoryId)).thenReturn(category())
        whenever(taskService.getTasksByBoard(boardId))
            .thenReturn(flowOf(task(categoryId), task(categoryId), task(null)))
        whenever(categoryService.deleteCategory(categoryId)).thenReturn(true)

        val result = tools.byName("delete_backlog_category").callTool(
            mapOf("categoryId" to categoryId.toString()),
            McpToolTestFixtures.confirmingExchange()
        )

        assertFalse(result.failed)
        // Only the two tasks in this category count, not the uncategorised one.
        assertTrue(result.text.contains("2 task(s)"), result.text)
        verify(categoryService).deleteCategory(categoryId)
    }

    @Test
    fun `should keep the category when the user declines`(): Unit = runBlocking {
        whenever(categoryService.getCategoryById(categoryId)).thenReturn(category())
        whenever(taskService.getTasksByBoard(boardId)).thenReturn(flowOf(task(categoryId)))

        val result = tools.byName("delete_backlog_category").callTool(
            mapOf("categoryId" to categoryId.toString()),
            McpToolTestFixtures.decliningExchange()
        )

        assertTrue(result.failed)
        verify(categoryService, never()).deleteCategory(any())
    }
}
