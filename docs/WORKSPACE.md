# NextAI workspace — 2026-12-05

The shared NextDesign `/nextai` screen now enables Dashboard, Agents, Usage and
Settings alongside Providers, Models, Connections and the existing chat.

| Section | Behavior |
| --- | --- |
| Dashboard | Registry counts, configured consumer routes, approval/enablement readiness and generation switch. Readiness is not a live health test. |
| Agents | Persistent named text profiles: instructions, server-owned route, fixed data classification, output limit and enablement. New profiles start disabled in the UI. Save before trying a profile. |
| Usage | Cumulative gateway request/success/failure counts, total/average latency and character counts; newest 200 metadata records. No prompts, responses, subject IDs, API keys, token accounting or verified billing. |
| Settings | Pause new gateway generation, disallow external leaf destinations, and lower input/output limits within the existing hard bounds. No policy or human-review bypass. |

## HTTP contract

All responses are `Cache-Control: no-store`. Existing institution, JWT and audience
checks apply. Reads require `nextai.view`; PUT requires `nextai.manage`; agent
execution requires `nextai.create`. No role or destination approval is granted.

- `GET /api/nextai/dashboard`: counts, routes, generationEnabled, requiresHumanReview.
- `GET /api/nextai/agents`: object indexed by stable agent ID.
- `PUT /api/nextai/agents/{id}`: name (100), instructions (2,000), routeId,
  dataClassification (PUBLIC/INTERNAL/CONFIDENTIAL), maxOutputTokens (1–8,192), enabled.
- `POST /api/nextai/agents/{id}/generate`: `{ "text": "..." }`, up to 12,000 characters.
  Resolves the saved profile and current route, then rechecks current registry
  approval, classification and gateway settings. Returns the existing gateway result.
- `GET /api/nextai/usage`: usage, persisted, billingVerified=false, scope=gateway.
- `GET /api/nextai/settings` and `PUT /api/nextai/settings`: generationEnabled,
  externalEnabled, localMaskingEnabled (default false for existing settings), maxInputCharacters (1–16,000), maxOutputTokens (1–8,192).

Agent IDs use the registry ID format. Profiles can reference a configured but
unavailable route; actual execution fails closed. Retirement uses enabled=false.
Instructions are text-generation guidance, not execution permissions. There are
no agent tools, autonomous actions, source connectors or voice capabilities in
this release. Agent output remains unverified and requires human review.

## Persistence and operations

`workspace-<registry filename>` sits beside `NEXTAI_REGISTRY_PATH`; for Harran this
is `/data/workspace-registry.json` in the existing persistent registry volume.
It contains profiles, settings and bounded usage metadata. Existing registry and
route files are unchanged. Atomic replacement, owner-only POSIX permissions and
one API writer per file follow the registry deployment model. Back up both files.
The file must not be edited while the API is running. Concurrent replicas,
configuration revision history and optimistic locking remain future work.

Settings and profile mutations only update memory after successful persistence.
Usage write failure preserves successful generation and avoids inducing duplicate
requests; the usage response explicitly reports persisted=false until a later
successful write. In-memory measurements can then be lost on restart.

Counters start with this release, not the institution's historical activity.
They cover requests reaching GatewayService, including connection tests, agent
runs and consumer/chat generation. Authentication/validation failures before the
gateway and legacy `/assist` or `/voice/suggest` are excluded. A hybrid is one
logical request, with the final actual target and fallback flag on success; latency
includes both attempts. Failed requests retain requested IDs only if they match
the bounded registry ID format. Costs, provider token totals, quotas and billing
reconciliation are not inferred from character counts.

Pause and request-size settings apply to new gateway calls. External-destination
policy is checked before each leaf execution, including hybrid fallback. Requests
already sent cannot be recalled. Pause, external-disable and request limits now also govern legacy assistance endpoints. External masking is always mandatory; localMaskingEnabled additionally requires masking on LOCAL generation.

English, Turkish, German and Arabic UI strings are included. Profile instructions
and registry names remain operator-authored content. Chat keeps its current
in-memory conversation behavior.

### Per-request agent data classification

`POST /api/nextai/agents/{id}/generate` accepts an optional `dataClassification` alongside `text`. The effective classification is the stricter of the saved profile and request (`PUBLIC < INTERNAL < CONFIDENTIAL < RESTRICTED`). Omitted values preserve existing profile behavior. NextSupport calls the existing `support-ai` profile with `CONFIDENTIAL`; a later remote route change is denied before transport rather than sending support text outside the local model boundary. This does not edit or create an agent profile.
