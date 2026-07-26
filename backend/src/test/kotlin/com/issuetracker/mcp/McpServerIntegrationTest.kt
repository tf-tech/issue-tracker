package com.issuetracker.mcp

import com.fasterxml.jackson.databind.ObjectMapper
import com.issuetracker.config.AbstractIntegrationTest
import io.modelcontextprotocol.client.McpClient
import io.modelcontextprotocol.client.McpSyncClient
import io.modelcontextprotocol.client.transport.WebClientStreamableHttpTransport
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest
import io.modelcontextprotocol.spec.McpSchema.CallToolResult
import io.modelcontextprotocol.spec.McpSchema.ClientCapabilities
import io.modelcontextprotocol.spec.McpSchema.ElicitResult
import io.modelcontextprotocol.spec.McpSchema.TextContent
import io.modelcontextprotocol.spec.ProtocolVersions
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpStatus
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.web.reactive.function.client.WebClient
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Drives the MCP endpoint with the SDK's own client, so the protocol itself is under
 * test — the handshake, the tool catalogue and a server-initiated confirmation dialog —
 * rather than just the handlers behind it.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class McpServerIntegrationTest : AbstractIntegrationTest() {

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.r2dbc.url") { getR2dbcUrl() }
            registry.add("spring.r2dbc.username") { getUsername() }
            registry.add("spring.r2dbc.password") { getPassword() }
            registry.add("spring.flyway.url") { getJdbcUrl() }
            registry.add("spring.flyway.user") { getUsername() }
            registry.add("spring.flyway.password") { getPassword() }
        }
    }

    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private val openClients = mutableListOf<McpSyncClient>()

    @AfterEach
    fun closeClients() {
        openClients.forEach { runCatching { it.closeGracefully() } }
        openClients.clear()
    }

    /**
     * @param confirmDeletions how the simulated user answers confirmation dialogs, or
     *   null to act as a client that cannot show them at all.
     */
    private fun connect(confirmDeletions: Boolean? = null): McpSyncClient {
        val transport = WebClientStreamableHttpTransport
            .builder(WebClient.builder().baseUrl("http://localhost:$port"))
            .endpoint("/mcp")
            .build()

        val specification = McpClient.sync(transport)
            .clientInfo(io.modelcontextprotocol.spec.McpSchema.Implementation("integration-test", "1.0.0"))
            .requestTimeout(Duration.ofSeconds(30))

        if (confirmDeletions != null) {
            specification
                .capabilities(ClientCapabilities.builder().elicitation().build())
                .elicitation { ElicitResult(ElicitResult.Action.ACCEPT, mapOf("confirm" to confirmDeletions)) }
        }

        val client = specification.build()
        client.initialize()
        openClients += client
        return client
    }

    private fun CallToolResult.textPayload(): String =
        content().filterIsInstance<TextContent>().joinToString("\n") { it.text() }

    private fun McpSyncClient.createBoard(name: String): String {
        val result = callTool(CallToolRequest("create_board", mapOf("name" to name)))
        assertFalse(result.isError == true, result.textPayload())
        return objectMapper.readTree(result.textPayload()).get("id").asText()
    }

    private fun McpSyncClient.boardNames(): List<String> {
        val result = callTool(CallToolRequest("list_boards", emptyMap()))
        return objectMapper.readTree(result.textPayload()).map { it.get("name").asText() }
    }

    @Test
    fun `should complete the handshake and announce its tools`() {
        val client = connect()

        val initialisation = client.initialize()

        assertEquals("issue-tracker", initialisation.serverInfo().name())
        assertEquals(
            ProtocolVersions.MCP_2025_11_25,
            initialisation.protocolVersion(),
            "The handshake should settle on the current protocol revision"
        )
        assertNotNull(initialisation.capabilities().tools(), "The server should advertise tools")
        assertTrue(
            initialisation.instructions().contains("BACKLOG"),
            "Instructions should describe the task statuses"
        )
    }

    @Test
    fun `should list all nineteen tools over the wire`() {
        val client = connect()

        val tools = client.listTools().tools()

        assertEquals(19, tools.size, tools.joinToString { it.name() })
        assertTrue(tools.all { !it.description().isNullOrBlank() })
    }

    @Test
    fun `should create and read back a board through tool calls`() {
        val client = connect()
        val name = "MCP integration ${System.nanoTime()}"

        client.createBoard(name)

        assertTrue(client.boardNames().contains(name))
    }

    @Test
    fun `should report a domain error as a tool error rather than a protocol failure`() {
        val client = connect()

        val result = client.callTool(
            CallToolRequest("get_board", mapOf("boardId" to "00000000-0000-0000-0000-000000000000"))
        )

        assertTrue(result.isError == true)
        assertTrue(result.textPayload().contains("Board not found"), result.textPayload())
    }

    @Test
    fun `should delete a board after the user confirms the dialog`() {
        val client = connect(confirmDeletions = true)
        val name = "To be deleted ${System.nanoTime()}"
        val boardId = client.createBoard(name)

        val result = client.callTool(CallToolRequest("delete_board", mapOf("boardId" to boardId)))

        assertFalse(result.isError == true, result.textPayload())
        assertFalse(client.boardNames().contains(name))
    }

    @Test
    fun `should keep the board when the user rejects the dialog`() {
        val client = connect(confirmDeletions = false)
        val name = "Kept ${System.nanoTime()}"
        val boardId = client.createBoard(name)

        val result = client.callTool(CallToolRequest("delete_board", mapOf("boardId" to boardId)))

        assertTrue(result.isError == true)
        assertTrue(client.boardNames().contains(name), "The board must survive a rejected confirmation")

        client.callTool(CallToolRequest("delete_board", mapOf("boardId" to boardId, "confirm" to true)))
    }

    @Test
    fun `should refuse to delete for a client that cannot confirm`() {
        // No elicitation capability, and no confirm argument either.
        val client = connect()
        val name = "Unconfirmable ${System.nanoTime()}"
        val boardId = client.createBoard(name)

        val result = client.callTool(CallToolRequest("delete_board", mapOf("boardId" to boardId)))

        assertTrue(result.isError == true)
        assertTrue(result.textPayload().contains("confirm"), result.textPayload())
        assertTrue(client.boardNames().contains(name))

        client.callTool(CallToolRequest("delete_board", mapOf("boardId" to boardId, "confirm" to true)))
    }

    @Test
    fun `should reject a foreign origin to prevent dns rebinding`() {
        val response = WebClient.builder().baseUrl("http://localhost:$port").build()
            .post()
            .uri("/mcp")
            .header("Origin", "https://evil.example")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .bodyValue("""{"jsonrpc":"2.0","id":1,"method":"ping"}""")
            .exchangeToMono { Mono -> Mono.toEntity(String::class.java) }
            .block()

        assertEquals(HttpStatus.FORBIDDEN, response?.statusCode)
    }
}
