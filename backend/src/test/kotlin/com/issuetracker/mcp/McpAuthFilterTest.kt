package com.issuetracker.mcp

import org.junit.jupiter.api.Test
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class McpAuthFilterTest {

    private val token = "s3cret-token"

    private var chainWasCalled = false

    private val chain = WebFilterChain { _ ->
        chainWasCalled = true
        Mono.empty()
    }

    private fun filter(properties: McpProperties, request: MockServerHttpRequest): ServerWebExchange {
        val exchange = MockServerWebExchange.from(request)
        McpAuthFilter(properties).filter(exchange, chain).block()
        return exchange
    }

    private fun mcpRequest(authorization: String? = null): MockServerHttpRequest {
        val builder = MockServerHttpRequest.post("/mcp")
        authorization?.let { builder.header(HttpHeaders.AUTHORIZATION, it) }
        return builder.build()
    }

    @Test
    fun `should let every request through when no token is configured`() {
        val exchange = filter(McpProperties(), mcpRequest())

        assertTrue(chainWasCalled)
        assertNull(exchange.response.statusCode)
    }

    @Test
    fun `should accept the configured bearer token`() {
        val exchange = filter(McpProperties(authToken = token), mcpRequest("Bearer $token"))

        assertTrue(chainWasCalled)
        assertNull(exchange.response.statusCode)
    }

    @Test
    fun `should reject a request without an authorization header`() {
        val exchange = filter(McpProperties(authToken = token), mcpRequest())

        assertFalse(chainWasCalled)
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.response.statusCode)
        assertEquals("Bearer", exchange.response.headers.getFirst(HttpHeaders.WWW_AUTHENTICATE))
    }

    @Test
    fun `should reject a wrong token`() {
        val exchange = filter(McpProperties(authToken = token), mcpRequest("Bearer wrong-token"))

        assertFalse(chainWasCalled)
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.response.statusCode)
    }

    @Test
    fun `should reject a non-bearer scheme carrying the right value`() {
        val exchange = filter(McpProperties(authToken = token), mcpRequest("Basic $token"))

        assertFalse(chainWasCalled)
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.response.statusCode)
    }

    @Test
    fun `should leave the rest api untouched`() {
        // The filter sits in the global chain, so it must only ever look at its own path.
        val exchange = filter(
            McpProperties(authToken = token),
            MockServerHttpRequest.get("/api/boards").build()
        )

        assertTrue(chainWasCalled)
        assertNull(exchange.response.statusCode)
    }

    @Test
    fun `should not guard a path that merely starts with the endpoint name`() {
        val exchange = filter(
            McpProperties(authToken = token),
            MockServerHttpRequest.get("/mcpanel").build()
        )

        assertTrue(chainWasCalled)
        assertNull(exchange.response.statusCode)
    }

    @Test
    fun `should guard sub-paths of the endpoint`() {
        val exchange = filter(
            McpProperties(authToken = token),
            MockServerHttpRequest.post("/mcp/message").build()
        )

        assertFalse(chainWasCalled)
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.response.statusCode)
    }
}
