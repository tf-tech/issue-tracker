package com.issuetracker.mcp.tools

import com.issuetracker.domain.TaskStatus
import com.issuetracker.dto.CreateTaskRequest
import com.issuetracker.dto.MoveTaskRequest
import com.issuetracker.dto.TaskResponse
import com.issuetracker.dto.UpdateTaskRequest
import com.issuetracker.exception.TaskNotFoundException
import com.issuetracker.mcp.McpToolTestFixtures
import com.issuetracker.mcp.byName
import com.issuetracker.mcp.callTool
import com.issuetracker.mcp.failed
import com.issuetracker.mcp.text
import com.issuetracker.service.TaskService
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskToolsTest {

    private val taskService: TaskService = mock()

    private val tools = TaskTools(
        taskService,
        McpToolTestFixtures.toolFactory,
        McpToolTestFixtures.results,
        McpToolTestFixtures.destructiveGuard
    ).tools()

    private val boardId = UUID.randomUUID()
    private val taskId = UUID.randomUUID()
    private val categoryId = UUID.randomUUID()

    private fun task(
        title: String = "Write docs",
        status: TaskStatus = TaskStatus.TODO,
        backlogCategoryId: UUID? = null
    ) = TaskResponse(
        taskId, boardId, title, "", status, 0, emptyList(), backlogCategoryId,
        Instant.now(), Instant.now()
    )

    @Test
    fun `should expose exactly the nine task tools`() {
        assertEquals(
            listOf(
                "list_tasks", "get_task", "create_task", "update_task", "move_task",
                "delete_task", "search_tasks", "search_tasks_global", "list_tags"
            ),
            tools.map { it.tool().name() }
        )
    }

    @Test
    fun `should list all tasks of a board when no status is given`() {
        whenever(taskService.getTasksByBoard(boardId)).thenReturn(flowOf(task()))

        val result = tools.byName("list_tasks").callTool(mapOf("boardId" to boardId.toString()))

        assertFalse(result.failed)
        verify(taskService).getTasksByBoard(boardId)
        verify(taskService, never()).getTasksByBoardAndStatus(any(), any())
    }

    @Test
    fun `should filter tasks by status case-insensitively`() {
        whenever(taskService.getTasksByBoardAndStatus(boardId, TaskStatus.IN_PROGRESS))
            .thenReturn(flowOf(task(status = TaskStatus.IN_PROGRESS)))

        val result = tools.byName("list_tasks")
            .callTool(mapOf("boardId" to boardId.toString(), "status" to "in_progress"))

        assertFalse(result.failed)
        verify(taskService).getTasksByBoardAndStatus(boardId, TaskStatus.IN_PROGRESS)
    }

    @Test
    fun `should list the valid statuses when an unknown one is passed`() {
        val result = tools.byName("list_tasks")
            .callTool(mapOf("boardId" to boardId.toString(), "status" to "ALMOST_DONE"))

        assertTrue(result.failed)
        assertTrue(result.text.contains("READY_FOR_DEPLOYMENT"), result.text)
    }

    @Test
    fun `should create a task with its required status and position`(): Unit = runBlocking {
        whenever(taskService.createTask(eq(boardId), any())).thenReturn(task())

        val result = tools.byName("create_task").callTool(
            mapOf(
                "boardId" to boardId.toString(),
                "title" to "Write docs",
                "status" to "TODO",
                "position" to 2,
                "tags" to listOf("docs")
            )
        )

        assertFalse(result.failed)
        verify(taskService).createTask(
            boardId,
            CreateTaskRequest("Write docs", "", TaskStatus.TODO, 2, listOf("docs"), null)
        )
    }

    @Test
    fun `should refuse to create a task without a position`() {
        val result = tools.byName("create_task").callTool(
            mapOf("boardId" to boardId.toString(), "title" to "Write docs", "status" to "TODO")
        )

        assertTrue(result.failed)
        assertTrue(result.text.contains("'position' is required"), result.text)
        verifyNoInteractions(taskService)
    }

    @Test
    fun `should keep the backlog category when only the position changes`(): Unit = runBlocking {
        // Reordering must not silently detach the task from its category.
        whenever(taskService.getTaskById(taskId)).thenReturn(task(backlogCategoryId = categoryId))
        whenever(taskService.updateTask(eq(taskId), any())).thenReturn(task(backlogCategoryId = categoryId))

        tools.byName("update_task").callTool(mapOf("taskId" to taskId.toString(), "position" to 3))

        val request = argumentCaptor<UpdateTaskRequest>()
        verify(taskService).updateTask(eq(taskId), request.capture())
        assertEquals(categoryId, request.firstValue.backlogCategoryId)
        assertEquals(3, request.firstValue.position)
    }

    @Test
    fun `should detach the backlog category when null is sent explicitly`(): Unit = runBlocking {
        whenever(taskService.updateTask(eq(taskId), any())).thenReturn(task())

        tools.byName("update_task").callTool(
            mapOf("taskId" to taskId.toString(), "position" to 1, "backlogCategoryId" to null)
        )

        val request = argumentCaptor<UpdateTaskRequest>()
        verify(taskService).updateTask(eq(taskId), request.capture())
        assertNull(request.firstValue.backlogCategoryId)
        // No read-back is needed when the caller addressed the category itself.
        verify(taskService, never()).getTaskById(any())
    }

    @Test
    fun `should move a task to a status and position`(): Unit = runBlocking {
        whenever(taskService.moveTask(eq(taskId), any())).thenReturn(task(status = TaskStatus.DONE))

        val result = tools.byName("move_task").callTool(
            mapOf("taskId" to taskId.toString(), "status" to "DONE", "position" to 0)
        )

        assertFalse(result.failed)
        verify(taskService).moveTask(taskId, MoveTaskRequest(TaskStatus.DONE, 0))
    }

    @Test
    fun `should delete a task once the user confirms`(): Unit = runBlocking {
        whenever(taskService.getTaskById(taskId)).thenReturn(task())

        val result = tools.byName("delete_task").callTool(
            mapOf("taskId" to taskId.toString()),
            McpToolTestFixtures.confirmingExchange()
        )

        assertFalse(result.failed)
        assertTrue(result.text.contains("Write docs"), result.text)
        verify(taskService).deleteTask(taskId)
    }

    @Test
    fun `should keep the task when the user declines`(): Unit = runBlocking {
        whenever(taskService.getTaskById(taskId)).thenReturn(task())

        val result = tools.byName("delete_task").callTool(
            mapOf("taskId" to taskId.toString()),
            McpToolTestFixtures.decliningExchange()
        )

        assertTrue(result.failed)
        verify(taskService, never()).deleteTask(any())
    }

    @Test
    fun `should report an unknown task as a tool error`(): Unit = runBlocking {
        whenever(taskService.getTaskById(taskId)).thenThrow(TaskNotFoundException(taskId))

        val result = tools.byName("get_task").callTool(mapOf("taskId" to taskId.toString()))

        assertTrue(result.failed)
        assertTrue(result.text.contains(taskId.toString()))
    }

    @Test
    fun `should search within a board`() {
        whenever(taskService.searchTasks(boardId, "docs")).thenReturn(flowOf(task()))

        val result = tools.byName("search_tasks")
            .callTool(mapOf("boardId" to boardId.toString(), "query" to "docs"))

        assertFalse(result.failed)
        verify(taskService).searchTasks(boardId, "docs")
    }

    @Test
    fun `should search across all boards`() {
        whenever(taskService.searchTasksGlobally("docs")).thenReturn(flowOf(task()))

        val result = tools.byName("search_tasks_global").callTool(mapOf("query" to "docs"))

        assertFalse(result.failed)
        verify(taskService).searchTasksGlobally("docs")
    }

    @Test
    fun `should list tags with an optional filter`(): Unit = runBlocking {
        whenever(taskService.getAllTags(boardId, "do")).thenReturn(listOf("docs"))

        val result = tools.byName("list_tags")
            .callTool(mapOf("boardId" to boardId.toString(), "query" to "do"))

        assertFalse(result.failed)
        assertEquals("[\"docs\"]", result.text)
    }
}
