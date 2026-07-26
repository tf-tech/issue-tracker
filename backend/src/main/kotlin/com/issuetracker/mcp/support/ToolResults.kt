package com.issuetracker.mcp.support

import com.fasterxml.jackson.databind.ObjectMapper
import io.modelcontextprotocol.spec.McpSchema.CallToolResult
import io.modelcontextprotocol.spec.McpSchema.TextContent

/**
 * Renders service results and failures as MCP tool results.
 *
 * Payloads are serialised with the application's [ObjectMapper], so timestamps appear
 * in the same ISO-8601 form as on the REST API.
 */
class ToolResults(private val objectMapper: ObjectMapper) {

    /** Serialises a DTO (or list of DTOs) as the tool's JSON response. */
    fun json(payload: Any?): CallToolResult =
        CallToolResult(listOf(TextContent(objectMapper.writeValueAsString(payload))), false)

    fun text(message: String): CallToolResult =
        CallToolResult(listOf(TextContent(message)), false)

    /**
     * A failed call. MCP reports tool failures in-band via `isError` rather than as a
     * protocol error, so the agent can read the reason and correct its next call.
     */
    fun error(message: String): CallToolResult =
        CallToolResult(listOf(TextContent(message)), true)
}
