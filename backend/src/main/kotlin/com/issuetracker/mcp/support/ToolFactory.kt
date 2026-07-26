package com.issuetracker.mcp.support

import com.issuetracker.exception.BoardNotFoundException
import com.issuetracker.exception.InvalidOperationException
import com.issuetracker.exception.TaskNotFoundException
import io.modelcontextprotocol.server.McpAsyncServerExchange
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import io.modelcontextprotocol.spec.McpSchema.CallToolResult
import io.modelcontextprotocol.spec.McpSchema.JsonSchema
import io.modelcontextprotocol.spec.McpSchema.Tool
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactor.mono
import org.slf4j.LoggerFactory
import reactor.core.publisher.Mono

/**
 * How a tool behaves, expressed as the hints MCP clients use to decide whether a call
 * needs review. The wiring to [ToolAnnotations] lives in one place so a tool cannot
 * accidentally advertise itself as read-only while it writes.
 */
enum class ToolBehaviour(
    internal val readOnly: Boolean,
    internal val destructive: Boolean,
    internal val idempotent: Boolean
) {
    /** Reads data without changing it. */
    READ_ONLY(readOnly = true, destructive = false, idempotent = true),

    /** Creates something new; calling it twice creates two records. */
    CREATE(readOnly = false, destructive = false, idempotent = false),

    /** Overwrites fields of an existing record; repeating it lands on the same state. */
    UPDATE(readOnly = false, destructive = false, idempotent = true),

    /** Removes data irreversibly. */
    DELETE(readOnly = false, destructive = true, idempotent = true)
}

/**
 * Builds MCP tool specifications from suspending handlers.
 *
 * Centralises the two concerns every tool shares: bridging Kotlin coroutines to the
 * SDK's Reactor API, and turning exceptions into in-band tool errors so a failed call
 * informs the agent instead of breaking the protocol session.
 */
class ToolFactory(private val results: ToolResults) {

    private val logger = LoggerFactory.getLogger(ToolFactory::class.java)

    fun tool(
        name: String,
        title: String,
        description: String,
        behaviour: ToolBehaviour,
        inputSchema: JsonSchema,
        handler: suspend (McpAsyncServerExchange, ToolArguments) -> CallToolResult
    ): AsyncToolSpecification {
        val tool = Tool.builder()
            .name(name)
            .title(title)
            .description(description)
            .inputSchema(inputSchema)
            .annotations(
                ToolAnnotations(
                    title,
                    behaviour.readOnly,
                    behaviour.destructive,
                    behaviour.idempotent,
                    // The tracker is a closed system: tools never reach beyond this database.
                    false,
                    null
                )
            )
            .build()

        return AsyncToolSpecification.builder()
            .tool(tool)
            .callHandler { exchange, request ->
                invoke(name, handler, exchange, ToolArguments(request.arguments() ?: emptyMap()))
            }
            .build()
    }

    private fun invoke(
        name: String,
        handler: suspend (McpAsyncServerExchange, ToolArguments) -> CallToolResult,
        exchange: McpAsyncServerExchange,
        arguments: ToolArguments
    ): Mono<CallToolResult> = mono {
        try {
            handler(exchange, arguments)
        } catch (e: CancellationException) {
            // A cancelled call is not a failed one — swallowing this would break
            // structured concurrency and log an error every time a client disconnects.
            throw e
        } catch (e: IllegalArgumentException) {
            results.error(e.message ?: "Invalid arguments for tool '$name'.")
        } catch (e: BoardNotFoundException) {
            results.error(e.message ?: "Board not found.")
        } catch (e: TaskNotFoundException) {
            results.error(e.message ?: "Task not found.")
        } catch (e: InvalidOperationException) {
            results.error(e.message ?: "Invalid operation.")
        } catch (e: Exception) {
            // Internal details stay in the log; the agent gets a safe, actionable message.
            logger.error("Tool '{}' failed", name, e)
            results.error("Tool '$name' failed unexpectedly. See the server log for details.")
        }
    }
}
