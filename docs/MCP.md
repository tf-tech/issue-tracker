# MCP Endpoint

The backend exposes every board, task and backlog category action over the
[Model Context Protocol](https://modelcontextprotocol.io), so an AI agent can work with
the tracker directly instead of going through the REST API by hand.

- **Endpoint:** `POST/GET/DELETE /mcp` on the same port as the application (default `8080`)
- **Transport:** Streamable HTTP, stateful (sessions via `Mcp-Session-Id`)
- **Protocol revision:** `2025-11-25`
- **Implementation:** MCP Java SDK (`io.modelcontextprotocol.sdk:mcp-spring-webflux`)

## Connecting a client

### Claude Code

```bash
claude mcp add --transport http issue-tracker http://localhost:8080/mcp
```

With a token configured (see [Authentication](#authentication)):

```bash
claude mcp add --transport http issue-tracker http://localhost:8080/mcp \
  --header "Authorization: Bearer $MCP_AUTH_TOKEN"
```

### Any other MCP client

Point it at `http://<host>:<port>/mcp` and select the *Streamable HTTP* transport
(sometimes listed as `streamable-http` or simply `http`). The server negotiates the
protocol revision during initialisation and also accepts older clients that request
`2025-06-18`, `2025-03-26` or `2024-11-05`.

### Verifying by hand

```bash
curl -s -X POST http://localhost:8080/mcp \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json, text/event-stream' \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{
       "protocolVersion":"2025-11-25","capabilities":{},
       "clientInfo":{"name":"curl","version":"1"}}}'
```

## Tools

19 tools, named after the action they perform. Every tool reports its behaviour through
the standard MCP annotations, so clients can tell reads from writes without calling them.

### Boards

| Tool | Behaviour | Purpose |
|---|---|---|
| `list_boards` | read-only | All boards with id, name, description and creation time. The usual entry point, since most other tools need a board id. |
| `get_board` | read-only | A single board by id. |
| `create_board` | write | Creates an empty board. Arguments: `name` (required), `description`. |
| `update_board` | write, idempotent | **Full replacement**, not a patch: `name` is required and omitting `description` clears it. |
| `delete_board` | **destructive** | Deletes the board *and all of its tasks and categories*. Confirmed with the user first. |

### Tasks

| Tool | Behaviour | Purpose |
|---|---|---|
| `list_tasks` | read-only | Tasks of a board ordered by position; optional `status` filter. |
| `get_task` | read-only | A single task by id. |
| `create_task` | write | `boardId`, `title`, `status` and `position` are required; `description`, `tags` and `backlogCategoryId` are optional. |
| `update_task` | write, idempotent | Partial update. Omitted fields keep their value; `"backlogCategoryId": null` detaches the task from its category. |
| `move_task` | write, idempotent | Sets `status` and `position` in one step and leaves everything else, including the category, untouched. |
| `delete_task` | **destructive** | Deletes one task. Confirmed with the user first. |
| `search_tasks` | read-only | Case-insensitive substring search over title, description and tags within one board. |
| `search_tasks_global` | read-only | The same search across every board; each result carries its `boardId`. |
| `list_tags` | read-only | Distinct tags of a board, sorted, with an optional substring filter. |

### Backlog categories

| Tool | Behaviour | Purpose |
|---|---|---|
| `list_backlog_categories` | read-only | Categories of a board, ordered by position. |
| `get_backlog_category` | read-only | A single category by id. |
| `create_backlog_category` | write | `boardId` and `name` required; `position` defaults to 0. |
| `update_backlog_category` | write, idempotent | Renames or repositions a category. |
| `delete_backlog_category` | **destructive** | Deletes the category; its tasks survive and become uncategorised. Confirmed with the user first. |

### Positions

Positions are dense and zero-based, counted per column (tasks) or per board
(categories). When reordering, send the new position for **every** task in the affected
column rather than shifting a single one — relative adjustments make positions drift
apart. This mirrors what the frontend's drag & drop does.

## Confirming destructive actions

`delete_board`, `delete_task` and `delete_backlog_category` never delete straight away.

1. The server first collects what exactly would be lost — the board name, how many tasks
   and categories go with it — and puts that into the confirmation message.
2. If the client supports **elicitation**, the server sends it an `elicitation/create`
   request and the client shows the user a dialog. Only an explicit acceptance proceeds;
   declining, cancelling or a failed dialog leaves the data untouched. Claude Code
   renders these dialogs automatically, with no configuration needed.
3. If the client does **not** support elicitation, the tool refuses and explains that the
   call must be repeated with `"confirm": true`. That argument exists solely for such
   clients.

Elicitation deliberately takes precedence over the `confirm` argument: a model can set
`confirm` itself, so it must not be able to bypass the user's dialog when one can be
shown.

`mcp.require-confirmation: false` disables the whole mechanism. Deletions then run
immediately — only appropriate for automated environments with disposable data.

## Configuration

All keys live under `mcp` (see `application.yml`).

| Key | Default | Meaning |
|---|---|---|
| `mcp.enabled` | `true` | Registers the endpoint. When false, no MCP bean is created at all. |
| `mcp.endpoint` | `/mcp` | Path of the endpoint. |
| `mcp.allowed-origins` | `http://localhost:*`, `http://127.0.0.1:*` | Accepted `Origin` values. Supports `host:*` port wildcards. |
| `mcp.allowed-hosts` | `localhost:*`, `127.0.0.1:*`, `[::1]:*` | Accepted `Host` values. An empty list disables the check. |
| `mcp.auth-token` | `${MCP_AUTH_TOKEN:}` | Bearer token. Empty means no authentication. |
| `mcp.require-confirmation` | `true` | Ask the user before destructive tools run. |

In the `prod` profile these are driven by `MCP_ENABLED`, `MCP_ALLOWED_ORIGINS`,
`MCP_ALLOWED_HOSTS` and `MCP_AUTH_TOKEN`.

## Security

### Origin and host validation

The MCP specification requires servers to validate the `Origin` header to prevent DNS
rebinding attacks, where a website in the user's browser talks to a local MCP server.

- A request **without** an `Origin` header passes — that is what non-browser MCP clients
  send.
- A request with an origin outside `mcp.allowed-origins` is rejected with **403**.
- A request whose `Host` is outside `mcp.allowed-hosts` is rejected with **421**.

> **Deploying under a domain?** The host defaults only cover localhost, so every MCP
> request against `https://tracker.example.com/mcp` would fail with 421. Either add the
> real host to `MCP_ALLOWED_HOSTS`, or clear it (`MCP_ALLOWED_HOSTS=`) when a reverse
> proxy already validates the host.

### Authentication

The endpoint has no authentication by default, which is fine for a backend bound to
localhost. Anything else needs a token:

```bash
export MCP_AUTH_TOKEN="$(openssl rand -hex 32)"
```

Every MCP request must then carry `Authorization: Bearer <token>`; requests without it
get **401**. The token is compared in constant time.

Note the exposure this endpoint represents: it offers full administration, including
cascading deletes, over the same port that serves the application. Do not publish it
without a token.

## Architecture

MCP is a second transport alongside REST, not a second implementation. Every tool calls
the same `BoardService`, `TaskService` and `BacklogCategoryService` that the controllers
use, so validation and business rules cannot drift apart.

```
McpToolRegistry ── BoardTools ──────────┐
                ── TaskTools ───────────┼──> services ──> repositories ──> PostgreSQL
                ── BacklogCategoryTools ┘
```

| File | Role |
|---|---|
| `mcp/McpServerConfig.kt` | Declares every MCP bean, the transport and the server itself |
| `mcp/McpProperties.kt` | Configuration |
| `mcp/McpAuthFilter.kt` | Bearer token check |
| `mcp/McpToolRegistry.kt` | Collects the providers' tools, rejects duplicate names |
| `mcp/support/ToolFactory.kt` | Coroutine bridge and error mapping shared by all tools |
| `mcp/support/ToolArguments.kt` | Validating access to call arguments |
| `mcp/support/ToolSchema.kt` | JSON Schema DSL for tool arguments |
| `mcp/support/DestructiveGuard.kt` | Confirmation for irreversible actions |
| `mcp/tools/*.kt` | The tool definitions themselves |

Notable points:

- **Stateful transport is required.** Confirmation dialogs are server-initiated requests,
  which need a channel back to the client. `WebFluxStatelessServerTransport` would not
  support them.
- **Every bean is declared in `McpServerConfig`** rather than component-scanned, so
  `mcp.enabled=false` really removes the feature. Scanned beans would otherwise leak into
  slices such as `@WebFluxTest`.
- **Errors are returned in-band.** A failing tool answers with `isError: true` and a
  readable message so the agent can correct its call, instead of breaking the session.
  Internal details stay in the server log.
- **`update_task` reads the category back.** The underlying update clears the backlog
  category whenever a position is sent without one — that is what lets drag & drop detach
  a task. The tool preserves the current category unless the caller explicitly sends
  `null`, so reordering does not lose it.

## Tests

| Test | Scope |
|---|---|
| `McpServerIntegrationTest` | The real protocol: handshake, negotiated revision, `tools/list`, tool calls, a live confirmation dialog, and the origin guard — driven by the SDK's own client |
| `McpToolRegistryTest` | The catalogue: 19 unique tools, all described, annotations matching actual behaviour |
| `BoardToolsTest`, `TaskToolsTest`, `BacklogCategoryToolsTest` | Handlers against mocked services, including both confirmation outcomes |
| `DestructiveGuardTest` | Accept, decline, cancel, dialog failure, and the no-elicitation fallback |
| `McpAuthFilterTest` | Bearer token accepted, missing and wrong tokens rejected, other paths untouched |
| `McpDisabledTest` | `mcp.enabled=false` leaves no bean and no endpoint behind, REST keeps working |
| `ToolArgumentsTest` | Argument validation and error messages |

80 tests in total.

```bash
./gradlew :backend:test --tests 'com.issuetracker.mcp.*'
```
