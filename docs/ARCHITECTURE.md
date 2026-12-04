# Central NextAI management layer

Status: executable local pilot, 2026-12-02. Initial management scope is Providers,
Models and Connections. Dashboard, Agents, Chat, Usage and Settings are now implemented; see [workspace contracts](WORKSPACE.md). Earlier pilot notes below retain historical limitations;
existing response-assistance features remain available. No provider is selected or
approved automatically. No production deployment or live paid-provider validation
is claimed.

## Repository ownership

The authenticated GitHub organization inventory identified independent `nextai`,
`nextlife` and `nextdeveloper` product repositories under
[human-centered-computing](https://github.com/human-centered-computing).
NextLife owns the Angular shell and management UI; NextAI owns the registry,
classification policy, adapters and versioned gateway; NextDeveloper consumes the
gateway through its existing provider adapter. Existing framework documents,
legacy service routes and other provider adapters are retained.

```mermaid
flowchart LR
  UI[NextLife management UI] -->|NextID JWT: view/manage| R[NextAI registry]
  Apps[NextDeveloper and NextLife applications] -->|NextID JWT: create| G[Gateway v1]
  R --> G
  G --> P[Approval and classification policy]
  P --> A[Provider adapters]
  A --> Cloud[OpenAI / Gemini / Anthropic API]
  A --> Local[Ollama loopback API]
  A --> Workers[Isolated Codex / Gemini CLI workers]
```

## Data and lifecycle

Registry maps use stable caller-selected IDs (`[a-z0-9][a-z0-9-]{0,63}`). PUT is
create-or-replace. There is no destructive delete: set `enabled=false` to retire a
provider, model or connection while preserving IDs and references.

| Record | Fields and invariants |
|---|---|
| Provider | name, type OPENAI/GEMINI/ANTHROPIC/LOCAL, enabled. Type cannot change while referenced. |
| Model | name, providerId, remoteId, enabled. Remote ID is passed only to its provider adapter. |
| Connection | name, providerId, type API/CODEX_CLI/GEMINI_CLI/LOCAL/HYBRID, endpoint, secretRef, enabled, approved, primaryConnectionId, fallbackConnectionId, fallbackModelId. |

A hybrid selects a primary leaf connection using the requested model and one
fallback leaf with its own model. Nested/self-referencing hybrids and incompatible
provider/model references are rejected, including updates that break existing
hybrids. Both targets must be enabled, approved and policy-compatible before any
request is sent. A transport failure (503) triggers at most one fallback; input,
authorization and classification errors never trigger fallback. Responses identify
the actual model and connection. A timeout may have consumed provider resources;
fallback is not an exactly-once or aggregate billing guarantee.

State is a JSON file at `NEXTAI_REGISTRY_PATH` (default `.runtime/registry.json`).
Writes use a synchronized in-process transaction and an atomic same-directory
rename; memory updates only after persistence succeeds. New files have owner-only
permissions on POSIX systems. Compose supplies a persistent named volume writable
by the non-root runtime user. **Run a single API instance per registry file.**
Concurrent processes/replicas, record history, optimistic concurrency and a shared
database are future work. Back up and restore the file with private filesystem
permissions. Registry contents contain metadata and secret references, never secret
values. A read permission is not a secret-management permission.

## Authorization and data policy

NextID signature, issuer, expiry, subject and `nextai-api` audience checks remain
in force. Every management/gateway operation also checks the institution claim.
`nextai.view` reads; `nextai.manage` writes and performs billable synthetic tests;
`nextai.create` invokes the gateway. Define the management role in NextID and
assign it explicitly to authorized operators; it is never granted by this code.
The UI hides mutation controls without that role. Backend checks are authoritative.
API responses use `Cache-Control: no-store`.

The gateway accepts PUBLIC and INTERNAL on approved targets; CONFIDENTIAL requires
a LOCAL connection and all hybrid targets to be local. RESTRICTED is denied.
`module` and `purpose` are request metadata, not authorization claims. This pilot
has institution-level permissions, not per-module/project/model entitlements.
Consumers must apply their own narrower task policy. NextDeveloper allows only
PUBLIC/INTERNAL. Legacy `/assist` now rejects CONFIDENTIAL/RESTRICTED and directs
consumers to the classification-aware gateway.

Cloud endpoints are fixed to official HTTPS API URLs; localhost and arbitrary
custom proxies cannot receive a cloud key through management input. Ollama is
restricted to loopback HTTP `/api/chat` by default. Additional exact local endpoints
may be configured by the operator using `NEXTAI_LOCAL_ENDPOINTS` (comma-separated);
only `/api/chat` and OpenAI-compatible `/v1/chat/completions` paths are supported.
Registry clients cannot extend this deployment allowlist. Redirects, URL credentials, query strings
and fragments are rejected. A container's loopback is the container itself: use a
shared network namespace/sidecar for local services. Non-loopback local addresses require an explicit operator allowlist entry. The Harran
deployment permits only `http://hcc-llama-cpp:8080/v1/chat/completions` for its existing
Qwen3 model service. LOCAL requests to that path use the OpenAI-compatible format
without sending any cloud credential.

Secret references match `NEXTAI_SECRET_[A-Z0-9_]+` and resolve only against the API
process environment at execution time. Missing values fail closed. Supply keys via
a protected runtime environment or secret manager injector; rotate through that
mechanism and restart the API for environment changes. The management UI never
accepts key values and the registry never returns them. Compose forwards the three
standard API key variables; custom names require an explicit deployment mapping.
The legacy provider environment is retained only for old assistance routes.

## Execution and bounds

`ModelAdapters.Adapter` normalizes text generation across official APIs, Ollama,
and the CLI worker protocol. HTTP requests have no tool definitions, no redirects,
a 3-second connect limit, a 30-second whole-response deadline, a 256 KiB response
buffer limit and a 16,000-character text output limit. Gateway text input is limited
to 10,000 characters and requested output to 2,048 tokens. Four concurrent gateway
requests are admitted per instance; overflow returns 429. This is not a billing
quota, rate limit or tenant-level fairness mechanism.

`POST /connections/{id}/test` sends a fixed PUBLIC synthetic prompt using a selected
model, returns healthy/code/latencyMs/checkedAt and actual fallback information,
and does not disclose generated content. It can incur cost. Health is an on-demand
result, not a scheduled monitor or stored history. It checks generation, not just
TCP reachability. `/actuator/health` remains process health only.

## CLI boundary

`workers/cli_worker.py` implements `nextai.cli.v1` for Codex and Gemini CLI. It binds
only to loopback, requires a deployment token (at least 32 characters), executes a
fixed argument list without a shell and sends prompt data through stdin. It uses
a disposable working directory/home and a minimal child environment containing
only that provider's credential. No personal CLI configuration, repository or MCP
server configuration is loaded. Codex shell execution and multi-agent features and
web search are disabled; Gemini gets a deny-all tool policy. CLI processes have a
25-second limit, bounded output, process-group cleanup and no prompt/error logging.
The output token request is advisory for CLI; character/byte limits are enforced.

Run one worker per CLI kind under a separate unprivileged account/container with
no host source mounts, limited CPU/memory/process count and restricted provider-only
egress. The Python bridge itself is **not an OS isolation boundary**. Install and
pin reviewed CLI versions in that environment. Local tests cover command assembly,
parsing and failures; actual CLI flags, authentication and deny-tool behavior still
require deployment smoke tests with those pinned versions before approval.

Set `NEXTAI_CLI_KIND=codex` with `OPENAI_API_KEY`, or `gemini` with `GEMINI_API_KEY`;
set `NEXTAI_WORKER_TOKEN` and optional `PORT`, then run `python3 workers/cli_worker.py`.
In the API process set `NEXTAI_CODEX_WORKER` or `NEXTAI_GEMINI_WORKER` to the worker's
loopback `/generate` URL and define a matching `NEXTAI_SECRET_*` containing the
worker token. A CLI connection's secretRef references that worker token, not the
provider key. The default Compose API image has no CLI installed or worker enabled.

## Consumer contract and compatibility

See [gateway-v1.openapi.json](gateway-v1.openapi.json) for the text-only gateway.
Consumers use stable NextAI IDs and never select vendor-specific HTTP formats.
Every result requires human review, is unverified and contains no executed actions.
It does not establish contribution, approval, factual correctness or release consent.
No embeddings, streaming, tool execution or code-application capability is implied.

NextDeveloper's `nextai-gateway` adapter now uses this contract. Configure
`NEXTAI_API_URL`, `NEXTAI_MODEL_ID`, `NEXTAI_CONNECTION_ID`, `NEXTAI_TOKEN_FILE`.
An external identity broker refreshes the private JWT file; the adapter rereads it
on each call. The token needs NextID institution scope, the NextAI audience and
`nextai.create`. Provider keys stay in NextAI/its workers. Configure HTTPS or an
institution-private service network. Existing direct adapters are retained and
must be migrated explicitly if central-only routing is required.

Legacy `/providers` retains its policy-summary response for existing callers;
`/registry/providers` is the management collection and `/providers/{id}` is a PUT
alias. `/policy`, `/voice/suggest` and `/assist` retain legacy configuration and
human-review semantics. They do not automatically use registry models.

## Validation and remaining work

Tests cover registry reload and reference integrity, scoped role denial, data
classification, unapproved/disabled destinations, hybrid fallback, vendor response
normalization, bounded responses, UI permission/loading/save/test behavior, CLI
command isolation and NextDeveloper token rotation/governed response validation.
All external-provider tests use synthetic local servers; no live provider keys or
customer input are used. NextLife management strings have English, Turkish,
German and Arabic resources and inherit the shell's language/RTL handling.

Remaining: live provider and pinned CLI smoke tests; production secret manager and
identity-token broker setup; immutable configuration audit/history; shared database
and multi-instance coordination; module/project entitlements; verified usage/billing
and quotas; broader accessibility/visual review and translation review; migration
of other consumers/direct routes; and the five out-of-scope management modules.

Protocol references: [OpenAI Chat](https://developers.openai.com/api/reference/resources/chat),
[Gemini generateContent](https://ai.google.dev/api/generate-content),
[Anthropic Messages](https://platform.claude.com/docs/en/api/messages/create),
[Codex non-interactive](https://developers.openai.com/codex/noninteractive/),
[Gemini headless](https://geminicli.com/docs/cli/headless/) and
[Gemini policy engine](https://geminicli.com/docs/reference/policy-engine/).

## NextDeveloper central-only migration — 2026-12-02

This supersedes the earlier optional direct-adapter migration notes. NextDeveloper
now defaults to `NEXTAI_CENTRAL_ONLY=true`. All production provider selections are
resolved through NextAI, including existing `codex-cli`, `gemini-cli`, `local-llm`,
`openai-codex`, `google-gemini` and `nextai-gateway` IDs. Anthropic and Hybrid are
also available as central catalog entries. Unknown/mock selections and NextAI
outages fail closed; production does not fall back to local/direct adapters.

NextAI loads its operator-managed alias bindings from `NEXTAI_ROUTES_PATH`.
Harran mounts NextConfig `NextAI/deployment/routes.json` read-only. Provider readiness
is derived from the current registry. `GET /gateway/v1/providers` requires view;
`POST /gateway/v1/providers/{id}/generate` requires create and resolves model and
connection exclusively on the server. Registry disable/approval/classification
checks run again for every generation. Restart the API after changing route bindings.

NextDeveloper uses its own `nextdeveloper-nextai` OAuth client-credentials identity,
with only `nextai.view`, `nextai.create`, institution scope and the NextAI audience.
Tokens are short-lived and refreshed automatically. Production no longer requires
the earlier externally refreshed JWT file. Provider API key variables and the direct
local endpoint are blanked in NextDeveloper; Git/Docker workspace integration retains
its existing host bridge configuration. Its direct AI execution methods are blocked
in central mode. Synthetic legacy adapters remain available only when central mode
is explicitly disabled (the test profile does so).

The existing trusted host subscription bridge can be used as the NextAI CLI transport
at an operator-configured `/v1/execute` URL. Only loopback/host.docker.internal bridge
hosts are accepted. The secret stays a server environment reference. This compatibility
transport uses the subscription account's default model, explicitly registered as
`remoteId=default`; it rejects named-model requests rather than pretending to select
a model. It passes the validated specialist role and bounded timeout. Host CLI credentials
remain on the host. Existing read-only/planning flags and trusted-host limitations
still apply: this bridge is not the isolated worker described earlier and does not
provide OS-level confidentiality or deny every possible tool. It is not a deployment
or product-action executor. Git publication/verification APIs remain separate from
NextAI and retain the existing task/revision and human gates.

The text gateway now supports up to 16,000 input characters, 8,192 requested output
tokens and 48,000 output characters for complete code drafts. The configured bridge
also limits the full wrapped prompt to 16,000 characters, so inputs near the request
limit may be rejected rather than truncated. HTTP adapters use a 175-second whole-body
deadline; a Hybrid can attempt two approved destinations. API JSON parsing permits
these bounded larger drafts. Consumers receive provenance IDs and review requirements;
no output is an approval, verified cost, or executed product change.

Live migration evidence: Local Qwen and Codex both generated synthetic drafts through
the scoped NextAI workload identity. Gemini's existing host login was detected, but
Google rejected the CLI with an unsupported-client error. Its record is retained and
disabled. Restore it only after a supported Google client/account or API setup passes
a new test. Cloud API routes remain disabled pending keys and approval. No API-key-based
cloud generation was run. See VALIDATION.md for runtime checks.

## Gemini subscription client migration — 2026-12-05

The Harran `gemini-cli` alias and `gemini-subscription-default` model now use the
existing installed Antigravity CLI through the authenticated host bridge. The
bridge prefers `agy` on PATH or `~/.gemini/bin/agy`; enterprise `gemini` remains
a fallback only when Antigravity is absent. No API key or named model is selected.
Antigravity usage/session status is checked; actual generation was also tested.
Requests use disposable working directories, plan mode, disabled slash expansion,
a bounded print timeout and session-only deny rules for file, command, URL and MCP
operations. JSON output must report SUCCESS before its response is accepted.
The existing trusted-host limits still apply; these settings are not OS isolation.
The user's interactive settings and stored login are unchanged. The shared bridge
was restarted; no API or frontend rebuild was required.

References: https://antigravity.google/docs/cli/headless and
https://antigravity.google/docs/permissions?tab=cli .

## Workspace extension — 2026-12-05

Dashboard, persistent text agent profiles, gateway usage measurements and bounded
operator settings are implemented. NextDesign owns the active UI. See
[WORKSPACE.md](WORKSPACE.md) for endpoints, permissions, persistence and limits.
The legacy assist routes remain separate; usage is not verified billing.
