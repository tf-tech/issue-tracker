package com.issuetracker.mcp.support

import com.issuetracker.mcp.McpProperties
import io.modelcontextprotocol.server.McpAsyncServerExchange
import io.modelcontextprotocol.spec.McpSchema.ClientCapabilities
import io.modelcontextprotocol.spec.McpSchema.ElicitRequest
import io.modelcontextprotocol.spec.McpSchema.ElicitResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import reactor.core.publisher.Mono
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DestructiveGuardTest {

    private val properties = McpProperties()
    private val guard = DestructiveGuard(properties)
    private val noArguments = ToolArguments(emptyMap())

    private fun exchangeWithElicitation(result: Mono<ElicitResult>): McpAsyncServerExchange {
        val exchange: McpAsyncServerExchange = mock()
        whenever(exchange.clientCapabilities)
            .thenReturn(ClientCapabilities.builder().elicitation().build())
        whenever(exchange.createElicitation(any())).thenReturn(result)
        return exchange
    }

    private fun exchangeWithoutElicitation(): McpAsyncServerExchange {
        val exchange: McpAsyncServerExchange = mock()
        whenever(exchange.clientCapabilities).thenReturn(ClientCapabilities.builder().build())
        return exchange
    }

    @Test
    fun `should approve when the user accepts and ticks the box`(): Unit = runTest {
        val exchange = exchangeWithElicitation(
            Mono.just(ElicitResult(ElicitResult.Action.ACCEPT, mapOf("confirm" to true)))
        )

        val decision = guard.confirm(exchange, noArguments, "Delete board \"Roadmap\".")

        assertEquals(DestructiveGuard.Decision.Approved, decision)
    }

    @Test
    fun `should reject when the user accepts the dialog without ticking the box`(): Unit = runTest {
        val exchange = exchangeWithElicitation(
            Mono.just(ElicitResult(ElicitResult.Action.ACCEPT, mapOf("confirm" to false)))
        )

        val decision = guard.confirm(exchange, noArguments, "Delete board \"Roadmap\".")

        assertIs<DestructiveGuard.Decision.Rejected>(decision)
    }

    @Test
    fun `should reject when the user declines`(): Unit = runTest {
        val exchange = exchangeWithElicitation(
            Mono.just(ElicitResult(ElicitResult.Action.DECLINE, null))
        )

        val decision = guard.confirm(exchange, noArguments, "Delete board \"Roadmap\".")

        assertIs<DestructiveGuard.Decision.Rejected>(decision)
    }

    @Test
    fun `should reject when the user cancels`(): Unit = runTest {
        val exchange = exchangeWithElicitation(
            Mono.just(ElicitResult(ElicitResult.Action.CANCEL, null))
        )

        val decision = guard.confirm(exchange, noArguments, "Delete board \"Roadmap\".")

        assertIs<DestructiveGuard.Decision.Rejected>(decision)
    }

    @Test
    fun `should reject rather than delete when the dialog fails`(): Unit = runTest {
        val exchange = exchangeWithElicitation(Mono.error(IllegalStateException("client gone")))

        val decision = guard.confirm(exchange, noArguments, "Delete board \"Roadmap\".")

        assertIs<DestructiveGuard.Decision.Rejected>(decision)
    }

    @Test
    fun `should show the dialog even when the caller already passed confirm`(): Unit = runTest {
        // A model can set confirm itself, so it must not be able to skip the user's dialog.
        val exchange = exchangeWithElicitation(
            Mono.just(ElicitResult(ElicitResult.Action.DECLINE, null))
        )

        val decision = guard.confirm(
            exchange,
            ToolArguments(mapOf("confirm" to true)),
            "Delete board \"Roadmap\"."
        )

        assertIs<DestructiveGuard.Decision.Rejected>(decision)
        verify(exchange).createElicitation(any<ElicitRequest>())
    }

    @Test
    fun `should fall back to the confirm argument when the client cannot show a dialog`(): Unit = runTest {
        val exchange = exchangeWithoutElicitation()

        val decision = guard.confirm(exchange, ToolArguments(mapOf("confirm" to true)), "Delete board.")

        assertEquals(DestructiveGuard.Decision.Approved, decision)
        verify(exchange, never()).createElicitation(any())
    }

    @Test
    fun `should refuse without the confirm argument when the client cannot show a dialog`(): Unit = runTest {
        val exchange = exchangeWithoutElicitation()

        val decision = guard.confirm(exchange, noArguments, "Delete board.")

        val rejected = assertIs<DestructiveGuard.Decision.Rejected>(decision)
        assert(rejected.reason.contains("\"confirm\": true")) {
            "The reason should tell the caller how to proceed, was: ${rejected.reason}"
        }
    }

    @Test
    fun `should skip confirmation entirely when it is switched off`(): Unit = runTest {
        val relaxedGuard = DestructiveGuard(McpProperties(requireConfirmation = false))
        val exchange: McpAsyncServerExchange = mock()

        val decision = relaxedGuard.confirm(exchange, noArguments, "Delete board.")

        assertEquals(DestructiveGuard.Decision.Approved, decision)
        verify(exchange, never()).createElicitation(any())
    }
}
