package com.issuetracker.mcp

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import com.issuetracker.mcp.support.DestructiveGuard
import com.issuetracker.mcp.support.ToolFactory
import com.issuetracker.mcp.support.ToolResults
import io.modelcontextprotocol.server.McpAsyncServerExchange
import io.modelcontextprotocol.spec.McpSchema.ClientCapabilities
import io.modelcontextprotocol.spec.McpSchema.ElicitResult
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import reactor.core.publisher.Mono

/**
 * The real collaborators the tools need, mirroring the application's Jackson setup so
 * serialised timestamps match what the REST API produces.
 */
object McpToolTestFixtures {

    val objectMapper: ObjectMapper = ObjectMapper().apply {
        registerKotlinModule()
        registerModule(JavaTimeModule())
        disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
    }

    val results = ToolResults(objectMapper)
    val toolFactory = ToolFactory(results)
    val destructiveGuard = DestructiveGuard(McpProperties())

    /** An exchange whose client answers every confirmation dialog the same way. */
    fun exchangeAnswering(action: ElicitResult.Action, confirmed: Boolean): McpAsyncServerExchange {
        val exchange: McpAsyncServerExchange = mock()
        whenever(exchange.clientCapabilities)
            .thenReturn(ClientCapabilities.builder().elicitation().build())
        whenever(exchange.createElicitation(any()))
            .thenReturn(Mono.just(ElicitResult(action, mapOf("confirm" to confirmed))))
        return exchange
    }

    fun confirmingExchange(): McpAsyncServerExchange =
        exchangeAnswering(ElicitResult.Action.ACCEPT, confirmed = true)

    fun decliningExchange(): McpAsyncServerExchange =
        exchangeAnswering(ElicitResult.Action.DECLINE, confirmed = false)
}
