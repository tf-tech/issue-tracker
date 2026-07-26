package com.issuetracker.mcp.tools

import com.issuetracker.domain.TaskStatus
import com.issuetracker.dto.CreateTaskRequest
import com.issuetracker.dto.MoveTaskRequest
import com.issuetracker.dto.UpdateTaskRequest
import com.issuetracker.mcp.McpToolProvider
import com.issuetracker.mcp.support.CONFIRM_ARGUMENT
import com.issuetracker.mcp.support.CONFIRM_ARGUMENT_DESCRIPTION
import com.issuetracker.mcp.support.DestructiveGuard
import com.issuetracker.mcp.support.ToolArguments
import com.issuetracker.mcp.support.ToolBehaviour
import com.issuetracker.mcp.support.ToolFactory
import com.issuetracker.mcp.support.ToolResults
import com.issuetracker.mcp.support.objectSchema
import com.issuetracker.service.TaskService
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import kotlinx.coroutines.flow.toList
import java.util.UUID

private const val BACKLOG_CATEGORY_ARGUMENT = "backlogCategoryId"

private val STATUS_VALUES = TaskStatus.entries.map { it.name }

private val STATUS_DESCRIPTION =
    "Task status, one of ${STATUS_VALUES.joinToString(", ")}."

/**
 * Task management: creating, reading, reordering, searching and deleting the work items
 * on a board.
 */
class TaskTools(
    private val taskService: TaskService,
    private val toolFactory: ToolFactory,
    private val results: ToolResults,
    private val destructiveGuard: DestructiveGuard
) : McpToolProvider {

    override fun tools(): List<AsyncToolSpecification> = listOf(
        listTasks(),
        getTask(),
        createTask(),
        updateTask(),
        moveTask(),
        deleteTask(),
        searchTasks(),
        searchTasksGlobally(),
        listTags()
    )

    private fun listTasks() = toolFactory.tool(
        name = "list_tasks",
        title = "List tasks",
        description = "Lists the tasks of a board, ordered by position. Pass 'status' to " +
            "restrict the result to a single column.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board whose tasks to list.", required = true)
            string("status", "Optional filter. $STATUS_DESCRIPTION", allowedValues = STATUS_VALUES)
        }
    ) { _, arguments ->
        val boardId = arguments.uuid("boardId")
        val status = arguments.optionalEnum("status", TaskStatus.entries.toTypedArray())
        val tasks = if (status != null) {
            taskService.getTasksByBoardAndStatus(boardId, status).toList()
        } else {
            taskService.getTasksByBoard(boardId).toList()
        }
        results.json(tasks)
    }

    private fun getTask() = toolFactory.tool(
        name = "get_task",
        title = "Get task",
        description = "Returns a single task by id, including its tags, position and backlog category.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("taskId", "Id of the task to read.", required = true)
        }
    ) { _, arguments ->
        results.json(taskService.getTaskById(arguments.uuid("taskId")))
    }

    private fun createTask() = toolFactory.tool(
        name = "create_task",
        title = "Create task",
        description = "Creates a task on a board. 'status' and 'position' are both required: " +
            "a task always lives in a specific column at a specific place. To append to the end " +
            "of a column, list its tasks first and use the next free position.",
        behaviour = ToolBehaviour.CREATE,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board to create the task on.", required = true)
            string("title", "Task title, 1 to 500 characters.", required = true)
            string("status", STATUS_DESCRIPTION, required = true, allowedValues = STATUS_VALUES)
            integer("position", "Zero-based position within the column.", required = true, minimum = 0)
            string("description", "Optional description, at most 10000 characters.")
            stringArray("tags", "Optional tags.")
            uuid(BACKLOG_CATEGORY_ARGUMENT, "Optional backlog category to file the task under.")
        }
    ) { _, arguments ->
        val task = taskService.createTask(
            arguments.uuid("boardId"),
            CreateTaskRequest(
                title = arguments.requiredNonBlankString("title"),
                description = arguments.optionalString("description") ?: "",
                status = arguments.optionalEnum("status", TaskStatus.entries.toTypedArray())
                    ?: throw IllegalArgumentException("Argument 'status' is required"),
                position = arguments.int("position"),
                tags = arguments.optionalStringList("tags") ?: emptyList(),
                backlogCategoryId = arguments.optionalUuid(BACKLOG_CATEGORY_ARGUMENT)
            )
        )
        results.json(task)
    }

    private fun updateTask() = toolFactory.tool(
        name = "update_task",
        title = "Update task",
        description = "Updates individual fields of a task. Omitted fields keep their current " +
            "value. Send \"$BACKLOG_CATEGORY_ARGUMENT\": null to detach the task from its " +
            "backlog category. When reordering several tasks, send the new position for every " +
            "task in the affected column, numbered from 0 upwards, instead of shifting one task.",
        behaviour = ToolBehaviour.UPDATE,
        inputSchema = objectSchema {
            uuid("taskId", "Id of the task to update.", required = true)
            string("title", "New title, 1 to 500 characters.")
            string("description", "New description, at most 10000 characters.")
            string("status", "New status. $STATUS_DESCRIPTION", allowedValues = STATUS_VALUES)
            integer("position", "New zero-based position within the column.", minimum = 0)
            stringArray("tags", "Replacement list of tags; replaces all existing tags.")
            nullableUuid(
                BACKLOG_CATEGORY_ARGUMENT,
                "New backlog category, or null to remove the task from its category."
            )
        }
    ) { _, arguments ->
        val taskId = arguments.uuid("taskId")
        val position = arguments.optionalInt("position")

        val task = taskService.updateTask(
            taskId,
            UpdateTaskRequest(
                title = arguments.optionalString("title"),
                description = arguments.optionalString("description"),
                status = arguments.optionalEnum("status", TaskStatus.entries.toTypedArray()),
                position = position,
                tags = arguments.optionalStringList("tags"),
                backlogCategoryId = resolveCategory(taskId, arguments, position)
            )
        )
        results.json(task)
    }

    /**
     * Keeps the category untouched unless the caller addressed it.
     *
     * The underlying update treats a missing category as "clear it" whenever a position
     * is present, which is what lets drag & drop detach a task. A tool caller that only
     * reorders would lose the category silently, so the current value is read back and
     * resent; an explicit `null` still detaches.
     */
    private suspend fun resolveCategory(
        taskId: UUID,
        arguments: ToolArguments,
        position: Int?
    ): UUID? {
        val addressed = arguments.isPresent(BACKLOG_CATEGORY_ARGUMENT)
        if (position != null && !addressed) {
            return taskService.getTaskById(taskId).backlogCategoryId
        }
        return arguments.optionalUuid(BACKLOG_CATEGORY_ARGUMENT)
    }

    private fun moveTask() = toolFactory.tool(
        name = "move_task",
        title = "Move task",
        description = "Moves a task to a status and position in one step, leaving its other " +
            "fields and its backlog category untouched. Use this for board drag & drop; use " +
            "update_task when you also need to change content.",
        behaviour = ToolBehaviour.UPDATE,
        inputSchema = objectSchema {
            uuid("taskId", "Id of the task to move.", required = true)
            string("status", "Target status. $STATUS_DESCRIPTION", required = true, allowedValues = STATUS_VALUES)
            integer("position", "Target zero-based position within the column.", required = true, minimum = 0)
        }
    ) { _, arguments ->
        val task = taskService.moveTask(
            arguments.uuid("taskId"),
            MoveTaskRequest(
                status = arguments.optionalEnum("status", TaskStatus.entries.toTypedArray())
                    ?: throw IllegalArgumentException("Argument 'status' is required"),
                position = arguments.int("position")
            )
        )
        results.json(task)
    }

    private fun deleteTask() = toolFactory.tool(
        name = "delete_task",
        title = "Delete task",
        description = "Permanently deletes a single task. The user is asked to confirm before " +
            "it is removed. Remaining tasks keep their positions, so renumber the column " +
            "afterwards if the gap matters.",
        behaviour = ToolBehaviour.DELETE,
        inputSchema = objectSchema {
            uuid("taskId", "Id of the task to delete.", required = true)
            boolean(CONFIRM_ARGUMENT, CONFIRM_ARGUMENT_DESCRIPTION)
        }
    ) { exchange, arguments ->
        val taskId = arguments.uuid("taskId")
        val task = taskService.getTaskById(taskId)

        val summary = "Delete task \"${task.title}\" (status ${task.status})."

        when (val decision = destructiveGuard.confirm(exchange, arguments, summary)) {
            is DestructiveGuard.Decision.Rejected -> results.error(decision.reason)
            DestructiveGuard.Decision.Approved -> {
                taskService.deleteTask(taskId)
                results.text("Deleted task \"${task.title}\" ($taskId).")
            }
        }
    }

    private fun searchTasks() = toolFactory.tool(
        name = "search_tasks",
        title = "Search tasks on a board",
        description = "Searches one board's tasks for a case-insensitive substring in the title, " +
            "description or tags. Returns each matching task once.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board to search in.", required = true)
            string("query", "Substring to look for.", required = true)
        }
    ) { _, arguments ->
        val tasks = taskService.searchTasks(
            arguments.uuid("boardId"),
            arguments.requiredNonBlankString("query")
        ).toList()
        results.json(tasks)
    }

    private fun searchTasksGlobally() = toolFactory.tool(
        name = "search_tasks_global",
        title = "Search tasks across all boards",
        description = "Searches every board's tasks for a case-insensitive substring in the " +
            "title, description or tags. Use this when the board is unknown; each result " +
            "carries its boardId.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            string("query", "Substring to look for.", required = true)
        }
    ) { _, arguments ->
        results.json(taskService.searchTasksGlobally(arguments.requiredNonBlankString("query")).toList())
    }

    private fun listTags() = toolFactory.tool(
        name = "list_tags",
        title = "List tags",
        description = "Lists the distinct tags used on a board, sorted alphabetically. Pass " +
            "'query' to filter them by substring.",
        behaviour = ToolBehaviour.READ_ONLY,
        inputSchema = objectSchema {
            uuid("boardId", "Id of the board whose tags to list.", required = true)
            string("query", "Optional substring filter.")
        }
    ) { _, arguments ->
        results.json(
            taskService.getAllTags(arguments.uuid("boardId"), arguments.optionalString("query"))
        )
    }
}
