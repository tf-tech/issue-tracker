package com.issuetracker.mcp.tools

import com.issuetracker.dto.BacklogCategoryResponse
import com.issuetracker.dto.BoardResponse
import com.issuetracker.dto.CreateBoardRequest
import com.issuetracker.dto.TaskResponse
import com.issuetracker.domain.TaskStatus
import com.issuetracker.exception.BoardNotFoundException
import com.issuetracker.mcp.McpToolTestFixtures
import com.issuetracker.mcp.byName
import com.issuetracker.mcp.callTool
import com.issuetracker.mcp.failed
import com.issuetracker.mcp.text
import com.issuetracker.service.BacklogCategoryService
import com.issuetracker.service.BoardService
import com.issuetracker.service.TaskService
import kotlinx.coroutines.flow.flowOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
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
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class BoardToolsTest {

    private val boardService: BoardService = mock()
    private val taskService: TaskService = mock()
    private val categoryService: BacklogCategoryService = mock()

    private val tools = BoardTools(
        boardService,
        taskService,
        categoryService,
        McpToolTestFixtures.toolFactory,
        McpToolTestFixtures.results,
        McpToolTestFixtures.destructiveGuard
    ).tools()

    private val boardId = UUID.randomUUID()

    private fun board(name: String = "Roadmap") =
        BoardResponse(boardId, name, "Quarterly plan", Instant.parse("2026-01-01T00:00:00Z"))

    private fun task() = TaskResponse(
        UUID.randomUUID(), boardId, "Task", "", TaskStatus.TODO, 0,
        emptyList(), null, Instant.now(), Instant.now()
    )

    private fun category() = BacklogCategoryResponse(
        UUID.randomUUID(), boardId, "Ideas", 0, Instant.now(), Instant.now()
    )

    @Test
    fun `should expose exactly the five board tools`() {
        assertEquals(
            listOf("list_boards", "get_board", "create_board", "update_board", "delete_board"),
            tools.map { it.tool().name() }
        )
    }

    @Test
    fun `should list boards as json`() {
        whenever(boardService.getAllBoards()).thenReturn(flowOf(board("A"), board("B")))

        val result = tools.byName("list_boards").callTool()

        assertFalse(result.failed)
        assertTrue(result.text.contains("\"name\":\"A\""))
        assertTrue(result.text.contains("\"name\":\"B\""))
    }

    @Test
    fun `should serialise timestamps as iso strings`(): Unit = runBlocking {
        whenever(boardService.getBoardById(boardId)).thenReturn(board())

        val result = tools.byName("get_board").callTool(mapOf("boardId" to boardId.toString()))

        assertTrue(result.text.contains("\"createdAt\":\"2026-01-01T00:00:00Z\""), result.text)
    }

    @Test
    fun `should report an unknown board as a tool error`(): Unit = runBlocking {
        whenever(boardService.getBoardById(boardId)).thenThrow(BoardNotFoundException(boardId))

        val result = tools.byName("get_board").callTool(mapOf("boardId" to boardId.toString()))

        assertTrue(result.failed)
        assertTrue(result.text.contains(boardId.toString()))
    }

    @Test
    fun `should reject a malformed board id without reaching the service`() {
        val result = tools.byName("get_board").callTool(mapOf("boardId" to "nope"))

        assertTrue(result.failed)
        assertTrue(result.text.contains("must be a UUID"))
        verifyNoInteractions(boardService)
    }

    @Test
    fun `should create a board`(): Unit = runBlocking {
        whenever(boardService.createBoard(any())).thenReturn(board("New"))

        val result = tools.byName("create_board")
            .callTool(mapOf("name" to "New", "description" to "Quarterly plan"))

        assertFalse(result.failed)
        verify(boardService).createBoard(CreateBoardRequest("New", "Quarterly plan"))
    }

    @Test
    fun `should reject a blank board name`() {
        val result = tools.byName("create_board").callTool(mapOf("name" to "  "))

        assertTrue(result.failed)
        assertTrue(result.text.contains("must not be blank"))
    }

    @Test
    fun `should delete a board once the user confirms`(): Unit = runBlocking {
        whenever(boardService.getBoardById(boardId)).thenReturn(board())
        whenever(taskService.getTasksByBoard(boardId)).thenReturn(flowOf(task(), task()))
        whenever(categoryService.getCategoriesByBoard(boardId)).thenReturn(flowOf(category()))

        val result = tools.byName("delete_board").callTool(
            mapOf("boardId" to boardId.toString()),
            McpToolTestFixtures.confirmingExchange()
        )

        assertFalse(result.failed)
        assertTrue(result.text.contains("2 task(s)"), result.text)
        assertTrue(result.text.contains("1 backlog category"), result.text)
        verify(boardService).deleteBoard(boardId)
    }

    @Test
    fun `should keep the board when the user declines`(): Unit = runBlocking {
        whenever(boardService.getBoardById(boardId)).thenReturn(board())
        whenever(taskService.getTasksByBoard(boardId)).thenReturn(flowOf(task()))
        whenever(categoryService.getCategoriesByBoard(boardId)).thenReturn(flowOf())

        val result = tools.byName("delete_board").callTool(
            mapOf("boardId" to boardId.toString()),
            McpToolTestFixtures.decliningExchange()
        )

        assertTrue(result.failed)
        verify(boardService, never()).deleteBoard(eq(boardId))
    }
}
