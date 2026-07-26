package com.issuetracker.mcp

import io.modelcontextprotocol.server.McpAsyncServerExchange
import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest
import io.modelcontextprotocol.spec.McpSchema.CallToolResult
import io.modelcontextprotocol.spec.McpSchema.TextContent
import org.mockito.kotlin.mock

/**
 * Invokes a tool the way the MCP server would, and waits for the result.
 *
 * Named `callTool` rather than `call` because [AsyncToolSpecification] already has a
 * `call()` record component, which would shadow an extension of that name.
 */
@Suppress("UNCHECKED_CAST")
fun AsyncToolSpecification.callTool(
    arguments: Map<String, Any?> = emptyMap(),
    exchange: McpAsyncServerExchange = mock()
): CallToolResult =
    callHandler()
        .apply(exchange, CallToolRequest(tool().name(), arguments as Map<String, Any>))
        .block() ?: error("Tool '${tool().name()}' returned no result")

/** The text payload of a tool result, which is how every tool here answers. */
val CallToolResult.text: String
    get() = content().filterIsInstance<TextContent>().joinToString("\n") { it.text() }

val CallToolResult.failed: Boolean
    get() = isError == true

fun List<AsyncToolSpecification>.byName(name: String): AsyncToolSpecification =
    firstOrNull { it.tool().name() == name } ?: error("No tool named '$name'")
