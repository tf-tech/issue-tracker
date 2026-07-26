package com.issuetracker.mcp.support

import com.issuetracker.exception.BoardNotFoundException
import com.issuetracker.mcp.McpToolTestFixtures
import com.issuetracker.mcp.byName
import com.issuetracker.mcp.callTool
import com.issuetracker.mcp.failed
import com.issuetracker.mcp.text
import io.modelcontextprotocol.server.McpAsyncServerExchange
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest
import kotlinx.coroutines.CancellationException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import java.util.UUID
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToolFactoryTest {

    private val factory = McpToolTestFixtures.toolFactory

    private fun failingTool(error: Throwable) = listOf(
        factory.tool(
            name = "explode",
            title = "Explode",
            description = "Always fails, for testing error mapping.",
            behaviour = ToolBehaviour.READ_ONLY,
            inputSchema = emptySchema()
        ) { _, _ -> throw error }
    )

    @Test
    fun `should turn a domain error into a readable tool error`() {
        val boardId = UUID.randomUUID()

        val result = failingTool(BoardNotFoundException(boardId)).byName("explode").callTool()

        assertTrue(result.failed)
        assertTrue(result.text.contains(boardId.toString()))
    }

    @Test
    fun `should hide internal details of an unexpected failure`() {
        val result = failingTool(IllegalStateException("connection pool exhausted at 0x7f"))
            .byName("explode")
            .callTool()

        assertTrue(result.failed)
        assertFalse(result.text.contains("0x7f"), "Internals must not leak to the caller")
        assertTrue(result.text.contains("explode"), result.text)
    }

    @Test
    fun `should propagate cancellation instead of reporting it as a failure`() {
        // A client that disconnects cancels the call; swallowing that would break
        // structured concurrency and log a spurious error.
        val specification = failingTool(CancellationException("client disconnected")).byName("explode")
        val exchange: McpAsyncServerExchange = mock()

        assertThrows<CancellationException> {
            specification.callHandler()
                .apply(exchange, CallToolRequest("explode", emptyMap()))
                .block()
        }
    }

    @Test
    fun `should tolerate a call without an arguments map`() {
        val specification = factory.tool(
            name = "no_args",
            title = "No arguments",
            description = "Takes nothing.",
            behaviour = ToolBehaviour.READ_ONLY,
            inputSchema = emptySchema()
        ) { _, _ -> McpToolTestFixtures.results.text("ok") }
        val exchange: McpAsyncServerExchange = mock()

        val result = specification.callHandler()
            .apply(exchange, CallToolRequest("no_args", null))
            .block()!!

        assertFalse(result.isError == true)
    }
}
