# Validation — 2026-12-02

Synthetic local tests; no live provider credentials, paid requests or production deployment.

| Check | Result |
|---|---|
| `mvn -f backend/pom.xml test` (NextAI) | 17 tests, zero failures/errors/skips |
| `python3 -m unittest discover -s workers -p 'test_*.py'` | 4 tests passed; subprocess behavior mocked |
| NextLife Angular management component tests | 4 tests passed |
| NextLife `npm run build` | Production build passed; existing NextVoice CSS budget warning (22 bytes over warning threshold) |
| `mvn -f pom.xml test` (NextDeveloper) | 14 core + 23 service tests; zero failures/errors/skips |
| NextDeveloper package build | Passed |
| Compose configuration with synthetic `.env.example` | Valid |
| Gateway OpenAPI JSON parse and changed-file whitespace checks | Passed |

Backend tests ran with host JDK 26 targeting the existing Java 21 project setting.
The Docker image's Java 21 build/runtime was not rebuilt or started in this task.
The execution environment initially blocked the loopback test listener and Angular
build workers; reruns with the necessary execution permission passed.

The new management UI was checked by component tests, Angular template compilation
and production bundling. Browser visual/accessibility review remains outstanding.
Actual Codex/Gemini CLI binary invocation and live cloud/Ollama generation remain
deployment smoke tests. The CLI tests validate command/environment construction,
parsing, output limits and failure handling with mocked subprocesses.

NextDeveloper had pre-existing UI/style/translation modifications before this task;
those were preserved. This task changed only its gateway adapter, service configuration,
architecture note and new gateway tests. Changes remain in the local product checkouts;
no commit, push or release was performed.

## Harran environment update — 2026-12-02

Following the user's report that the domain still showed the old page, the local
working-tree NextLife UI and NextAI API were built and published to the existing
Harran Docker environment. The image build ran the backend checks on Java 21.
The public `/nextai` page returned 200; the served `chunk-C6DRNWMN.js` matched the
new UI container's management component byte-for-byte. The API container was healthy,
`/actuator/health` returned UP, `/data` was writable by its runtime user, and the
public management API returned 401 without authentication. Authenticated browser
interaction and live provider calls were not performed.

Rollback images were retained as `hcc/nextlife-ui:before-nextai-management` and
`hcc/nextai:before-management`. The institutional NextAI Compose configuration now
mounts the registry volume and forwards the standard secret references. No live
provider was approved, and no identity role was granted.

This update used explicit local source overrides with preparation skipped. The
reviewed source lock has not been changed to an uncommitted working tree. A future
standard pinned-source rebuild must first include these changes in the selected
reviewed source revision; otherwise it can restore the older implementation.

## Provider catalog and local generation — 2026-12-02

Added the Harran catalog through authenticated management API requests, preserving
existing IDs: 5 providers, 4 models and 8 connections. The catalog is maintained at
NextConfig `harran.edu.tr/NextAI/deployment/catalog.json`. A temporary scoped setup
client was removed after use. No user credentials or model input were exported.

Qwen3 8B Q4_K_M was discovered on the existing llama.cpp service. The NextAI local
connection test returned healthy with an actual generation in 6,000 ms. Public-domain
authenticated registry retrieval returned 200 with all five providers. The backend
image passed 20 Java 21 tests and the container is healthy.

OpenAI, Gemini and Anthropic API models/connections are disabled pending API keys
and destination approval. Codex CLI and Gemini CLI are installed and authenticated
on the host's existing NextDeveloper bridge; their NextAI-specific workers are not
configured, so these registry connections remain disabled. Ollama is not installed;
its connection remains disabled. The Local → OpenAI hybrid is disabled until its
cloud fallback is configured. No cloud generation or paid connection test was run.

Cloud model template IDs were checked against the official OpenAI model catalog,
Google model catalog and Anthropic model overview. They are configuration templates,
not a claim of account entitlement or successful generation.

## NextDeveloper central-only migration — 2026-12-02

- NextAI: 22 tests passed under the Java 21 image build.
- NextDeveloper: 14 core and 27 service tests passed under the Java 21 image build.
- UI: JavaScript syntax check and 2 four-language/RTL resource tests passed.
- New tests verify that central aliases resolve against current registry approval,
  direct adapters are never called (including on gateway errors), mock selections
  are rejected in central mode, workload tokens use client credentials/cache correctly,
  and subscription bridge calls preserve the specialist role without pretending to
  select an unsupported named model.
- Live NextAI generation with the scoped workload identity succeeded for Local Qwen
  and Codex (latest Codex synthetic request: approximately 14 seconds).
- Generation from the actual NextDeveloper API container through its own NextID
  workload credentials, NextAI and Local Qwen succeeded.
- The running NextDeveloper integration status reports `NEXTAI_CENTRAL_ONLY` and
  its registered provider IDs come from NextAI. The public-domain UI script matched
  the current central-routing UI build. API, UI and NextAI containers were healthy.
- Gemini CLI generation failed: Google explicitly rejects the installed client as
  no longer supported for the individual Code Assist service. The login-presence
  probe alone was insufficient evidence of readiness. The connection is retained
  but disabled in NextAI and reported unavailable by NextDeveloper. No direct bypass
  or mock success was substituted. Supported Google client/account or API setup is
  required, followed by a fresh test.

Existing cloud API keys remain unset; their routes are disabled. No cloud API key
was requested through chat or printed. The new workload secret was generated and
stored only in private ignored runtime files. Its JWT was verified to contain only
NextAI view/create roles, institution scope, audience and expiry. Temporary setup
clients were deleted after use. Git/Docker bridge access remains separate; no product
repository publication, merge, deploy or task approval was executed during tests.

The NextAI and NextDeveloper application updates were deployed to the existing Harran
Docker environment using explicit local source overrides. Reviewed source lock files
remain unchanged; commit/review the intended source revisions before a future standard
pinned-source rebuild. Rollback images were preserved as `hcc/nextai:before-central-nextdeveloper`
and `hcc/nextdeveloper:before-central-nextai`.

## NextAI chat — 2026-12-04

The shared NextDesign frontend now renders a working chat on `/nextai`, using
`GET /api/nextai/gateway/v1/providers` and the existing server-resolved generation
route. Provider selection is explicit and lists only enabled catalog entries.
The UI checks `nextai.create`; backend institution, role, approval and classification
checks remain authoritative. PUBLIC/INTERNAL are selectable; CONFIDENTIAL requires
a LOCAL route. Provider and classification are fixed until a new conversation.

Conversation history exists only in component memory and is sent on each turn to
the selected destination. No browser storage or conversation database was added.
Input plus history is bounded to 12,000 characters to leave room for gateway/bridge
wrappers; excess context is rejected without truncation. Responses render as plain
text with model/request provenance and the human-review notice. Failed requests
preserve the input and completed history. Duplicate sends are blocked while waiting.
English, Turkish, German and Arabic strings are included.

Validation: 14 NextAI frontend tests passed (8 chat, 4 management, 2 legacy voice)
in the pinned Node 26 / Angular 22 Docker build environment. Production bundling
passed. A synthetic Turkish arithmetic request through the existing scoped
NextDeveloper workload identity and NextAI `local-llm` route returned a real Qwen3
answer in 6.2 seconds, with human review required, unverified status and no executed
actions. This was a local-model call, with no new provider key or permission grant.
The browser reached the NextID login page; authenticated visual interaction was
not performed. Host node_modules points to the older NextLife dependencies, so
host build/test attempts were superseded by the successful pinned Docker checks.

The local release `local-20261204-235800` was applied through NextConfig's existing
rollback-capable frontend release script to all eight running shared-frontend
consumers. HTTPS `/nextai` returned 200; the served NextAI chat chunk matched the
running NextLife UI container byte-for-byte. The gateway catalog returned 401
without authentication. Source changes remain uncommitted; this is a local pilot
release, not a published Git revision.

## Gemini subscription via installed Antigravity — 2026-12-05

The installed `~/.gemini/bin/agy` was discovered outside PATH. No Antigravity
installation or login migration was performed. CLI version was initially 1.5.23
and its installed updater subsequently reported 1.5.24. The shared host bridge
now resolves this subscription client for the existing `gemini-cli` alias.
Session-only restrictions use plan mode, disabled slash expansion and deny rules
for file, command, URL and MCP operations. Four new client-selection/command/JSON
contract tests plus the existing related bridge suites passed: 21 tests total.

A direct bridge generation succeeded twice (19.8 and 22.9 seconds). The first
NextAI gateway attempt returned 503; a subsequent attempt succeeded in 25.9
seconds with `modelId=gemini-subscription-default`, human review required,
unverified status and no executed actions. This demonstrates live connectivity,
not a reliability benchmark or guarantee. Both model and connection are enabled
in the running registry and the NextConfig catalog. The temporary scoped setup
identity was removed after the management API update. Cloud API-key routes remain
disabled. No API/frontend rebuild was needed; only the host bridge was restarted.
Source changes remain local and uncommitted.
