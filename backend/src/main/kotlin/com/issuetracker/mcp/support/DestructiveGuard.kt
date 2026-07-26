package com.issuetracker.mcp.support

import com.issuetracker.mcp.McpProperties
import io.modelcontextprotocol.server.McpAsyncServerExchange
import io.modelcontextprotocol.spec.McpSchema.ElicitRequest
import io.modelcontextprotocol.spec.McpSchema.ElicitResult
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.slf4j.LoggerFactory

/** Name of the fallback argument used when the client cannot display a dialog. */
const val CONFIRM_ARGUMENT = "confirm"

/**
 * Description shared by every destructive tool's `confirm` argument, so the fallback
 * behaves identically across tools.
 */
const val CONFIRM_ARGUMENT_DESCRIPTION =
    "Set to true to carry out this irreversible deletion. Only consulted when the MCP " +
        "client cannot display a confirmation dialog; ask the user first and never set it on " +
        "your own initiative."

/**
 * Obtains user confirmation before an irreversible action runs.
 *
 * Clients that advertise the elicitation capability are asked directly, which puts the
 * decision with the person rather than the model. Clients without that capability fall
 * back to an explicit `confirm` argument. Elicitation takes precedence: if a dialog can
 * be shown, a model-supplied `confirm` must not be able to skip it.
 */
class DestructiveGuard(private val properties: McpProperties) {

    private val logger = LoggerFactory.getLogger(DestructiveGuard::class.java)

    sealed interface Decision {
        data object Approved : Decision
        data class Rejected(val reason: String) : Decision
    }

    /**
     * @param summary what exactly will be destroyed, including collateral damage such as
     *   cascading deletes. Shown verbatim to the user.
     */
    suspend fun confirm(
        exchange: McpAsyncServerExchange,
        arguments: ToolArguments,
        summary: String
    ): Decision {
        if (!properties.requireConfirmation) {
            return Decision.Approved
        }

        if (!supportsElicitation(exchange)) {
            return confirmViaArgument(arguments)
        }

        val result = requestConfirmation(exchange, summary)
            ?: return Decision.Rejected("Confirmation could not be obtained, so nothing was deleted.")

        return if (result.action() == ElicitResult.Action.ACCEPT && result.content()?.get(CONFIRM_ARGUMENT) == true) {
            Decision.Approved
        } else {
            logger.info("Destructive action declined by user: {}", summary)
            Decision.Rejected("The user declined the deletion, so nothing was changed.")
        }
    }

    private fun supportsElicitation(exchange: McpAsyncServerExchange): Boolean =
        exchange.clientCapabilities?.elicitation() != null

    private suspend fun requestConfirmation(
        exchange: McpAsyncServerExchange,
        summary: String
    ): ElicitResult? {
        val request = ElicitRequest.builder()
            .message("$summary\n\nThis cannot be undone. Proceed?")
            .requestedSchema(
                mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        CONFIRM_ARGUMENT to mapOf(
                            "type" to "boolean",
                            "title" to "Confirm deletion",
                            "description" to "Tick to delete permanently."
                        )
                    ),
                    "required" to listOf(CONFIRM_ARGUMENT)
                )
            )
            .build()

        return runCatching { exchange.createElicitation(request).awaitSingleOrNull() }
            .onFailure { logger.warn("Elicitation request failed: {}", it.message) }
            .getOrNull()
    }

    private fun confirmViaArgument(arguments: ToolArguments): Decision =
        if (arguments.optionalBoolean(CONFIRM_ARGUMENT) == true) {
            Decision.Approved
        } else {
            Decision.Rejected(
                "This client cannot display a confirmation dialog. Ask the user to confirm, " +
                    "then repeat the call with \"$CONFIRM_ARGUMENT\": true."
            )
        }
}
