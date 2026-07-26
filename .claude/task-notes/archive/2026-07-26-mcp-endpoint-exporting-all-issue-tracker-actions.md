# Task: MCP endpoint exporting all issue-tracker actions

**Started:** 2026-07-26
**Last update:** 2026-07-26 15:43

## Scope
Streamable HTTP MCP server at /mcp exposing 19 tools over the existing services, destructive ops confirmed via elicitation, fully documented and tested

## Progress

- 2026-07-26 15:23 — Component-scanned MCP beans broke @WebFluxTest: McpAuthFilter was pulled in as a WebFilter but McpProperties only existed via @EnableConfigurationProperties on the (unloaded) config. Declare every MCP bean in McpServerConfig instead — also makes mcp.enabled=false actually remove everything.

- 2026-07-26 15:28 — Kotlin expression-body tests ending in verify(mock).method() return a non-Unit type, and JUnit 5 then silently skips them — 8 of 54 MCP tests never ran. Always write fun `name`(): Unit = runBlocking { }, and cross-check written-vs-ran counts from the XML reports.

- 2026-07-26 15:43 — MCP endpoint green: 125 backend tests (80 MCP), 155 frontend tests, type-check and lint clean. Verified live against a throwaway PostgreSQL container: handshake negotiates 2025-11-25, 19 tools listed, create_board via MCP visible over REST, delete refused without confirmation and executed with it, origin guard 403, bearer token 401/200.

- 2026-07-26 15:43 — Self-review found ToolFactory swallowing CancellationException in its catch-all, which would break structured concurrency on client disconnect. Fixed with a rethrow plus ToolFactoryTest.

## Decisions

## Open

## Next session
