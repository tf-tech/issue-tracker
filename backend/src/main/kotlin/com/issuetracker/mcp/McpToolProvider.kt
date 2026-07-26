package com.issuetracker.mcp

import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification

/**
 * Contributes a group of related tools to the MCP server.
 *
 * Implementations are picked up automatically, so adding a new tool group means adding
 * one bean rather than touching the server configuration.
 */
interface McpToolProvider {
    fun tools(): List<AsyncToolSpecification>
}
