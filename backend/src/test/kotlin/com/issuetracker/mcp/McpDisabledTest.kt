package com.issuetracker.mcp

import com.issuetracker.config.AbstractIntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import kotlin.test.assertTrue

/**
 * Switching the feature off must remove it entirely — no endpoint, and no leftover beans
 * such as the request filter, which would otherwise keep guarding a path that no longer
 * exists.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["mcp.enabled=false"]
)
@ActiveProfiles("test")
class McpDisabledTest : AbstractIntegrationTest() {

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

    @Autowired
    private lateinit var context: ApplicationContext

    @Autowired
    private lateinit var webTestClient: WebTestClient

    @Test
    fun `should not register any mcp bean`() {
        listOf(
            McpAuthFilter::class.java,
            McpToolRegistry::class.java,
            McpToolProvider::class.java
        ).forEach { type ->
            assertTrue(
                context.getBeanNamesForType(type).isEmpty(),
                "${type.simpleName} should not exist when mcp.enabled is false"
            )
        }
    }

    @Test
    fun `should not serve the mcp endpoint`() {
        webTestClient.post()
            .uri("/mcp")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .bodyValue("""{"jsonrpc":"2.0","id":1,"method":"ping"}""")
            .exchange()
            .expectStatus().isNotFound
    }

    @Test
    fun `should leave the rest api working`() {
        webTestClient.get()
            .uri("/api/boards")
            .exchange()
            .expectStatus().isOk
    }
}
