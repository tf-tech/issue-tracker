package com.issuetracker.mcp

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Configuration for the Model Context Protocol endpoint.
 *
 * The endpoint exposes every board, task and backlog category action as an MCP tool,
 * including administrative ones. It is therefore guarded on two independent levels:
 * the transport (origin/host validation plus an optional bearer token) and the agent
 * (elicitation-based confirmation for destructive tools).
 *
 * @property enabled whether the MCP endpoint is registered at all
 * @property endpoint path of the single MCP endpoint, serving POST, GET and DELETE
 * @property allowedOrigins origins accepted on the `Origin` header. A request without
 *   the header passes, which is what non-browser MCP clients send; a request carrying
 *   an origin outside this list is rejected with 403. Supports `host:*` port wildcards.
 * @property allowedHosts hosts accepted on the `Host` header, rejected with 421
 *   otherwise. An empty list disables host checking, which is the right setting when a
 *   reverse proxy already terminates and validates the host.
 * @property authToken bearer token required on every MCP request. Empty means no token
 *   check, which is only appropriate for a backend bound to localhost.
 * @property requireConfirmation whether destructive tools must be confirmed by the user
 *   before they execute. Turning this off removes the safety net for cascading deletes.
 */
@ConfigurationProperties(prefix = "mcp")
data class McpProperties(
    val enabled: Boolean = true,
    val endpoint: String = "/mcp",
    val allowedOrigins: List<String> = listOf("http://localhost:*", "http://127.0.0.1:*"),
    val allowedHosts: List<String> = listOf("localhost:*", "127.0.0.1:*", "[::1]:*"),
    val authToken: String = "",
    val requireConfirmation: Boolean = true
) {
    val isAuthTokenConfigured: Boolean
        get() = authToken.isNotBlank()
}
