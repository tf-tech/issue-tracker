package com.issuetracker.mcp

import com.fasterxml.jackson.databind.ObjectMapper
import com.issuetracker.mcp.support.DestructiveGuard
import com.issuetracker.mcp.support.ToolFactory
import com.issuetracker.mcp.support.ToolResults
import com.issuetracker.mcp.tools.BacklogCategoryTools
import com.issuetracker.mcp.tools.BoardTools
import com.issuetracker.mcp.tools.TaskTools
import com.issuetracker.service.BacklogCategoryService
import com.issuetracker.service.BoardService
import com.issuetracker.service.TaskService
import io.modelcontextprotocol.json.McpJsonMapper
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper
import io.modelcontextprotocol.server.McpAsyncServer
import io.modelcontextprotocol.server.McpServer
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator
import io.modelcontextprotocol.server.transport.ServerTransportSecurityValidator
import io.modelcontextprotocol.server.transport.WebFluxStreamableServerTransportProvider
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.web.reactive.function.server.RouterFunction
import java.time.Duration

private const val SERVER_NAME = "issue-tracker"

/**
 * How long a server-initiated request may wait for the client. Confirmation dialogs sit
 * in front of a person, so this is deliberately far longer than a machine round-trip.
 */
private val CLIENT_REQUEST_TIMEOUT: Duration = Duration.ofMinutes(5)

private val KEEP_ALIVE_INTERVAL: Duration = Duration.ofSeconds(30)

private val INSTRUCTIONS = """
    Issue tracker for boards, tasks and backlog categories.

    A board holds tasks; each task has a status (BACKLOG, TODO, IN_PROGRESS,
    READY_FOR_DEPLOYMENT, DONE), a position within its column and optional tags.
    Backlog categories group the tasks of a board in the backlog view.

    Positions are dense and zero-based per column or category. When reordering, send the
    new position for every affected task rather than shifting a single one, otherwise
    positions drift apart.

    Deleting a board also deletes its tasks and categories. Deletions ask the user for
    confirmation before they run.
""".trimIndent()

/**
 * Publishes the MCP endpoint over Streamable HTTP.
 *
 * The stateful transport is required rather than incidental: confirmation dialogs are
 * server-initiated requests, which need a channel back to the client that the stateless
 * transport does not provide.
 *
 * Every MCP bean is declared here instead of being component-scanned, so that switching
 * `mcp.enabled` off removes the feature completely rather than leaving stray beans — in
 * particular the request filter — behind.
 */
@Configuration
@EnableConfigurationProperties(McpProperties::class)
@ConditionalOnProperty(prefix = "mcp", name = ["enabled"], havingValue = "true", matchIfMissing = true)
class McpServerConfig(private val properties: McpProperties) {

    /**
     * Reuses the application's [ObjectMapper] so MCP payloads serialise identically to
     * the REST API — in particular timestamps as ISO-8601 rather than epoch numbers.
     */
    @Bean
    fun mcpJsonMapper(objectMapper: ObjectMapper): McpJsonMapper = JacksonMcpJsonMapper(objectMapper)

    /** Runs before everything else so an unauthenticated request never reaches a tool. */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    fun mcpAuthFilter(): McpAuthFilter = McpAuthFilter(properties)

    @Bean
    fun mcpToolResults(objectMapper: ObjectMapper): ToolResults = ToolResults(objectMapper)

    @Bean
    fun mcpToolFactory(mcpToolResults: ToolResults): ToolFactory = ToolFactory(mcpToolResults)

    @Bean
    fun mcpDestructiveGuard(): DestructiveGuard = DestructiveGuard(properties)

    @Bean
    fun boardTools(
        boardService: BoardService,
        taskService: TaskService,
        categoryService: BacklogCategoryService,
        mcpToolFactory: ToolFactory,
        mcpToolResults: ToolResults,
        mcpDestructiveGuard: DestructiveGuard
    ): BoardTools = BoardTools(
        boardService, taskService, categoryService, mcpToolFactory, mcpToolResults, mcpDestructiveGuard
    )

    @Bean
    fun taskTools(
        taskService: TaskService,
        mcpToolFactory: ToolFactory,
        mcpToolResults: ToolResults,
        mcpDestructiveGuard: DestructiveGuard
    ): TaskTools = TaskTools(taskService, mcpToolFactory, mcpToolResults, mcpDestructiveGuard)

    @Bean
    fun backlogCategoryTools(
        categoryService: BacklogCategoryService,
        taskService: TaskService,
        mcpToolFactory: ToolFactory,
        mcpToolResults: ToolResults,
        mcpDestructiveGuard: DestructiveGuard
    ): BacklogCategoryTools = BacklogCategoryTools(
        categoryService, taskService, mcpToolFactory, mcpToolResults, mcpDestructiveGuard
    )

    @Bean
    fun mcpToolRegistry(toolProviders: List<McpToolProvider>): McpToolRegistry =
        McpToolRegistry(toolProviders)

    @Bean
    fun mcpSecurityValidator(): ServerTransportSecurityValidator =
        DefaultServerTransportSecurityValidator.builder()
            .allowedOrigins(properties.allowedOrigins)
            .allowedHosts(properties.allowedHosts)
            .build()

    @Bean
    fun mcpTransportProvider(
        mcpJsonMapper: McpJsonMapper,
        mcpSecurityValidator: ServerTransportSecurityValidator
    ): WebFluxStreamableServerTransportProvider =
        WebFluxStreamableServerTransportProvider.builder()
            .jsonMapper(mcpJsonMapper)
            .messageEndpoint(properties.endpoint)
            .securityValidator(mcpSecurityValidator)
            .keepAliveInterval(KEEP_ALIVE_INTERVAL)
            .build()

    @Bean
    fun mcpRouterFunction(mcpTransportProvider: WebFluxStreamableServerTransportProvider): RouterFunction<*> =
        mcpTransportProvider.routerFunction

    @Bean(destroyMethod = "close")
    fun mcpAsyncServer(
        mcpTransportProvider: WebFluxStreamableServerTransportProvider,
        toolRegistry: McpToolRegistry
    ): McpAsyncServer =
        McpServer.async(mcpTransportProvider)
            .serverInfo(SERVER_NAME, serverVersion())
            .instructions(INSTRUCTIONS)
            .requestTimeout(CLIENT_REQUEST_TIMEOUT)
            .capabilities(ServerCapabilities.builder().tools(false).build())
            .tools(toolRegistry.toolSpecifications())
            .build()

    /** Reads the version from the packaged JAR; falls back to a marker when run from classes. */
    private fun serverVersion(): String =
        javaClass.`package`?.implementationVersion ?: "development"
}
