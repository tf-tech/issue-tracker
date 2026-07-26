package com.issuetracker.mcp

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

private const val BEARER_PREFIX = "Bearer "

/**
 * Enforces the bearer token on the MCP endpoint when one is configured.
 *
 * Without a token the filter passes every request through, which keeps local
 * development frictionless while still allowing a deployment to require credentials.
 */
class McpAuthFilter(private val properties: McpProperties) : WebFilter {

    private val expectedToken: ByteArray = properties.authToken.toByteArray(StandardCharsets.UTF_8)

    override fun filter(exchange: ServerWebExchange, chain: WebFilterChain): Mono<Void> {
        if (!properties.isAuthTokenConfigured || !isMcpRequest(exchange)) {
            return chain.filter(exchange)
        }

        if (!hasValidToken(exchange)) {
            exchange.response.statusCode = HttpStatus.UNAUTHORIZED
            exchange.response.headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
            return exchange.response.setComplete()
        }

        return chain.filter(exchange)
    }

    private fun isMcpRequest(exchange: ServerWebExchange): Boolean {
        val path = exchange.request.path.value()
        return path == properties.endpoint || path.startsWith("${properties.endpoint}/")
    }

    private fun hasValidToken(exchange: ServerWebExchange): Boolean {
        val header = exchange.request.headers.getFirst(HttpHeaders.AUTHORIZATION) ?: return false
        if (!header.startsWith(BEARER_PREFIX)) {
            return false
        }
        val presented = header.removePrefix(BEARER_PREFIX).trim().toByteArray(StandardCharsets.UTF_8)
        // Constant-time comparison so a wrong token cannot be narrowed down by timing.
        return MessageDigest.isEqual(presented, expectedToken)
    }
}
