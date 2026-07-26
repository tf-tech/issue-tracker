package com.issuetracker.mcp.tools

import com.issuetracker.dto.BacklogCategoryResponse
import com.issuetracker.dto.CreateBacklogCategoryRequest
import com.issuetracker.dto.UpdateBacklogCategoryRequest
import com.issuetracker.mcp.McpToolProvider
import com.issuetracker.mcp.support.CONFIRM_ARGUMENT
import com.issuetracker.mcp.support.CONFIRM_ARGUMENT_DESCRIPTION
import com.issuetracker.mcp.support.DestructiveGuard
import com.issuetracker.mcp.support.ToolBehaviour
import com.issuetracker.mcp.support.ToolFactory
import com.issuetracker.mcp.support.ToolResults
import com.issuetracker.mcp.support.objectSchema
import com.issuetracker.service.BacklogCategoryService
import com.issuetracker.service.TaskService
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import kotlinx.coroutines.flow.count
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.toList
import java.util.UUID

/**
 * Backlog category administration: the groups that organise a board's backlog.
 */
class BacklogCategoryTools(
    private val categoryService: BacklogCategoryService,
    private val taskService: TaskService,
    private val toolFactory: ToolFactory,
    private val results: ToolResults,
    private val destructiveGuard: DestructiveGuard
) : McpToolProvider {

    override fun tools(): List<AsyncToolSpecification> = listOf(
        listCategories(),
        getCategory(),
        createCategory(),
        updateCategory(),
        deleteCategory()
    )

    private fun listCategories() = toolFactory.tool(
        name = "list_backlog_categories",
        title = "List backlog categories",
        description = "Lists a board's backlog categories ordered by position. Tasks reference " +
            "these by their backlogCategoryId; tasks without one appear as uncategorised.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board whose categories to list.", required = true)
        }
    ) { _, arguments ->
        results.json(categoryService.getCategoriesByBoard(arguments.uuid("boardId")).toList())
    }

    private fun getCategory() = toolFactory.tool(
        name = "get_backlog_category",
        title = "Get backlog category",
        description = "Returns a single backlog category by id.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("categoryId", "Id of the backlog category to read.", required = true)
        }
    ) { _, arguments ->
        val categoryId = arguments.uuid("categoryId")
        categoryService.getCategoryById(categoryId)
            ?.let { results.json(it) }
            ?: results.error(notFound(categoryId))
    }

    private fun createCategory() = toolFactory.tool(
        name = "create_backlog_category",
        title = "Create backlog category",
        description = "Creates a backlog category on a board. Categories are ordered by " +
            "'position', numbered from 0 upwards.",
        behaviour = ToolBehaviour.CREATE,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board to create the category on.", required = true)
            string("name", "Category name, 1 to 255 characters.", required = true)
            integer("position", "Zero-based position among the board's categories, default 0.", minimum = 0)
        }
    ) { _, arguments ->
        val category = categoryService.createCategory(
            arguments.uuid("boardId"),
            CreateBacklogCategoryRequest(
                name = arguments.requiredNonBlankString("name"),
                position = arguments.optionalInt("position") ?: 0
            )
        )
        results.json(category)
    }

    private fun updateCategory() = toolFactory.tool(
        name = "update_backlog_category",
        title = "Update backlog category",
        description = "Renames or repositions a backlog category. Omitted fields keep their " +
            "current value. When reordering, send the new position for every category of the " +
            "board, numbered from 0 upwards.",
        behaviour = ToolBehaviour.UPDATE,
        inputSchema = objectSchema {
            uuid("categoryId", "Id of the backlog category to update.", required = true)
            string("name", "New name, 1 to 255 characters.")
            integer("position", "New zero-based position among the board's categories.", minimum = 0)
        }
    ) { _, arguments ->
        val categoryId = arguments.uuid("categoryId")
        val category = categoryService.updateCategory(
            categoryId,
            UpdateBacklogCategoryRequest(
                name = arguments.optionalString("name"),
                position = arguments.optionalInt("position")
            )
        )
        category?.let { results.json(it) } ?: results.error(notFound(categoryId))
    }

    private fun deleteCategory() = toolFactory.tool(
        name = "delete_backlog_category",
        title = "Delete backlog category",
        description = "Permanently deletes a backlog category. Its tasks are kept and become " +
            "uncategorised. The user is asked to confirm before it is removed.",
        behaviour = ToolBehaviour.DELETE,
        inputSchema = objectSchema {
            uuid("categoryId", "Id of the backlog category to delete.", required = true)
            boolean(CONFIRM_ARGUMENT, CONFIRM_ARGUMENT_DESCRIPTION)
        }
    ) { exchange, arguments ->
        val categoryId = arguments.uuid("categoryId")
        val category = categoryService.getCategoryById(categoryId)
            ?: return@tool results.error(notFound(categoryId))

        val affectedTasks = countTasksIn(category)
        val summary = "Delete backlog category \"${category.name}\". " +
            "$affectedTasks task(s) will become uncategorised but are kept."

        when (val decision = destructiveGuard.confirm(exchange, arguments, summary)) {
            is DestructiveGuard.Decision.Rejected -> results.error(decision.reason)
            DestructiveGuard.Decision.Approved -> {
                if (categoryService.deleteCategory(categoryId)) {
                    results.text(
                        "Deleted backlog category \"${category.name}\" ($categoryId). " +
                            "$affectedTasks task(s) are now uncategorised."
                    )
                } else {
                    results.error(notFound(categoryId))
                }
            }
        }
    }

    private suspend fun countTasksIn(category: BacklogCategoryResponse): Int =
        taskService.getTasksByBoard(category.boardId)
            .filter { it.backlogCategoryId == category.id }
            .count()

    private fun notFound(categoryId: UUID): String = "Backlog category not found with id: $categoryId"
}
