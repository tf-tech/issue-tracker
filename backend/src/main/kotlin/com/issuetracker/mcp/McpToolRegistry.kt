package com.issuetracker.mcp

import io.modelcontextprotocol.server.McpServerFeatures.AsyncToolSpecification
import org.slf4j.LoggerFactory

/**
 * Collects the tools of every [McpToolProvider] into the list the MCP server publishes.
 *
 * Duplicate names are rejected on startup: MCP addresses tools by name, so a collision
 * would silently shadow one of them.
 */
class McpToolRegistry(private val providers: List<McpToolProvider>) {

    private val logger = LoggerFactory.getLogger(McpToolRegistry::class.java)

    fun toolSpecifications(): List<AsyncToolSpecification> {
        val specifications = providers.flatMap { it.tools() }

        val duplicates = specifications
            .groupingBy { it.tool().name() }
            .eachCount()
            .filterValues { it > 1 }
            .keys

        require(duplicates.isEmpty()) {
            "Duplicate MCP tool names: ${duplicates.sorted().joinToString(", ")}"
        }

        logger.info("Registered {} MCP tools", specifications.size)
        return specifications
    }
}
