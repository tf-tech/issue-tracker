package com.issuetracker.mcp.tools

import com.issuetracker.dto.CreateBoardRequest
import com.issuetracker.dto.UpdateBoardRequest
import com.issuetracker.mcp.McpToolProvider
import com.issuetracker.mcp.support.CONFIRM_ARGUMENT
import com.issuetracker.mcp.support.CONFIRM_ARGUMENT_DESCRIPTION
import com.issuetracker.mcp.support.DestructiveGuard
import com.issuetracker.mcp.support.ToolBehaviour
import com.issuetracker.mcp.support.ToolFactory
import com.issuetracker.mcp.support.ToolResults
import com.issuetracker.mcp.support.emptySchema
import com.issuetracker.mcp.support.objectSchema
import com.issuetracker.service.BacklogCategoryService
import com.issuetracker.service.BoardService
import com.issuetracker.service.TaskService
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import kotlinx.coroutines.flow.count
import kotlinx.coroutines.flow.toList

/**
 * Board administration: the containers that own every task and backlog category.
 */
class BoardTools(
    private val boardService: BoardService,
    private val taskService: TaskService,
    private val categoryService: BacklogCategoryService,
    private val toolFactory: ToolFactory,
    private val results: ToolResults,
    private val destructiveGuard: DestructiveGuard
) : McpToolProvider {

    override fun tools(): List<AsyncToolSpecification> = listOf(
        listBoards(),
        getBoard(),
        createBoard(),
        updateBoard(),
        deleteBoard()
    )

    private fun listBoards() = toolFactory.tool(
        name = "list_boards",
        title = "List boards",
        description = "Lists every board with its id, name, description and creation time. " +
            "Start here when you need a board id for any other tool.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = emptySchema()
    ) { _, _ ->
        results.json(boardService.getAllBoards().toList())
    }

    private fun getBoard() = toolFactory.tool(
        name = "get_board",
        title = "Get board",
        description = "Returns a single board by id.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board to read.", required = true)
        }
    ) { _, arguments ->
        results.json(boardService.getBoardById(arguments.uuid("boardId")))
    }

    private fun createBoard() = toolFactory.tool(
        name = "create_board",
        title = "Create board",
        description = "Creates a new board and returns it, including the generated id. " +
            "A new board starts empty: it has no tasks and no backlog categories.",
        behaviour = ToolBehaviour.CREATE,
        inputSchema = objectSchema {
            string("name", "Board name, 1 to 255 characters.", required = true)
            string("description", "Optional description, at most 2000 characters.")
        }
    ) { _, arguments ->
        val board = boardService.createBoard(
            CreateBoardRequest(
                name = arguments.requiredNonBlankString("name"),
                description = arguments.optionalString("description")
            )
        )
        results.json(board)
    }

    private fun updateBoard() = toolFactory.tool(
        name = "update_board",
        title = "Update board",
        description = "Replaces a board's name and description. This is a full replacement, " +
            "not a partial update: 'name' is required, and omitting 'description' clears any " +
            "existing description. Read the board first if you want to keep the current values.",
        behaviour = ToolBehaviour.UPDATE,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board to update.", required = true)
            string("name", "New board name, 1 to 255 characters.", required = true)
            string("description", "New description. Omit to clear it.")
        }
    ) { _, arguments ->
        val board = boardService.updateBoard(
            arguments.uuid("boardId"),
            UpdateBoardRequest(
                name = arguments.requiredNonBlankString("name"),
                description = arguments.optionalString("description")
            )
        )
        results.json(board)
    }

    private fun deleteBoard() = toolFactory.tool(
        name = "delete_board",
        title = "Delete board",
        description = "Permanently deletes a board together with all of its tasks and backlog " +
            "categories. This cascade cannot be undone. The user is asked to confirm before " +
            "anything is removed.",
        behaviour = ToolBehaviour.DELETE,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board to delete.", required = true)
            boolean(CONFIRM_ARGUMENT, CONFIRM_ARGUMENT_DESCRIPTION)
        }
    ) { exchange, arguments ->
        val boardId = arguments.uuid("boardId")
        val board = boardService.getBoardById(boardId)
        val taskCount = taskService.getTasksByBoard(boardId).count()
        val categoryCount = categoryService.getCategoriesByBoard(boardId).count()

        val summary = "Delete board \"${board.name}\" including $taskCount task(s) " +
            "and $categoryCount backlog category/categories."

        when (val decision = destructiveGuard.confirm(exchange, arguments, summary)) {
            is DestructiveGuard.Decision.Rejected -> results.error(decision.reason)
            DestructiveGuard.Decision.Approved -> {
                boardService.deleteBoard(boardId)
                results.text(
                    "Deleted board \"${board.name}\" ($boardId) with $taskCount task(s) " +
                        "and $categoryCount backlog category/categories."
                )
            }
        }
    }
}
