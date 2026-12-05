# NextAI API usage and privacy contract

Status: implemented local text pilot. Canonical developer page: `/nextdeveloper/nextai`. No tool execution, voice-agent execution, dynamic NextEthics approval engine or production privacy guarantee is implied.

## Start here

All NextLife modules call NextAI instead of storing vendor keys or calling external models directly. Use `GET /api/nextai/gateway/v1/providers` to discover operator-configured consumer routes and `POST /api/nextai/gateway/v1/providers/{id}/generate` to invoke a route. Route IDs are institution configuration; never invent a route ID or infer readiness from a provider name. A catalog entry is readiness metadata, not a live health result.

For administrative model selection, `GET /models` and `/connections` supply IDs for `POST /gateway/v1/generate`. Both forms execute through the same gateway and privacy boundary. Named agent execution also uses the same gateway.

## Authentication and roles

Use an existing NextID OAuth Authorization Code + PKCE session for interactive use. Trusted modules use an operator-provisioned confidential workload client with `client_credentials`; no shared browser client secret or password grant. The API verifies signature, issuer, expiry, subject and audience `nextai-api`. The `institution_id` claim or authorized `institution_ids` must contain this configured institution. Realm roles are exact:

| Operation | Role |
| --- | --- |
| Policy, catalog, model/connection lists, settings, dashboard, usage and agent reads | `nextai.view` |
| Generation, consumer-route invocation and agent execution | `nextai.create` |
| Provider/model/connection changes, settings, agent profiles and connection tests | `nextai.manage` |

A documentation link never grants these roles. Never paste a real token or vendor key into documentation, source control, a prompt or an external support request. Errors and responses use no-store caching.

## Synthetic consumer-route example

The variable NEXTAI_TOKEN must contain a valid short-lived scoped NextID access token. It is not a vendor API key. Commands below use only fictional content; they do not approve a destination or create a route.

```sh
NEXTAI_BASE=https://nextlife.harran.edu.tr/api/nextai
curl --fail --silent --show-error "$NEXTAI_BASE/gateway/v1/providers" \
  -H "Authorization: Bearer $NEXTAI_TOKEN"
# Choose an enabled, approved route ID from that response.
curl --fail --silent --show-error "$NEXTAI_BASE/gateway/v1/providers/<route-id>/generate" \
  -H "Authorization: Bearer $NEXTAI_TOKEN" -H 'Content-Type: application/json' \
  -d '{"module":"NextDeveloper","purpose":"technical_review","dataClassification":"INTERNAL","text":"Summarize this fictional technical example.","maxOutputTokens":256}'
```

Treat the `text` result as unverified output requiring human review. Use `requestId` for safe support correlation; the actual `modelId`, `connectionId` and `fallbackUsed` describe what ran. `executedActions` remains empty. Do not mistake a generated draft for approval, completed work or verified evidence.

## Implemented endpoints

Paths below are relative to `/api/nextai`; no API is executed by the documentation page.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/policy` | Assistance readiness and authoritative privacy policy metadata |
| GET | `/gateway/v1/providers` | Consumer route catalog |
| POST | `/gateway/v1/providers/{id}/generate` | Generate through an operator-owned route |
| POST | `/gateway/v1/generate` | Generate with explicitly supplied registered modelId/connectionId |
| GET | `/registry/providers`, `/models`, `/connections` | Management registry reads |
| PUT | `/registry/providers/{id}`, `/models/{id}`, `/connections/{id}` | Exact manage permission; typed registry updates |
| POST | `/connections/{id}/test` | Synthetic connectivity check using modelId; same gateway policy |
| GET | `/dashboard`, `/usage` | Bounded metadata; no prompt or response logs |
| GET/PUT | `/settings` | Institution-managed generation, egress, local masking and input/output limits |
| GET | `/agents` | Saved text-agent profiles |
| PUT | `/agents/{id}` | Save a profile; does not grant tools or approval authority |
| POST | `/agents/{id}/generate` | Run saved instructions through the configured route |
| POST | `/assist`, `/voice/suggest` | Legacy text assistance; always masked and now governed by pause/external/size settings |

`/voice/suggest` is a legacy text endpoint, not audio streaming. Its legacy body has no classification field; it must not be used for confidential/restricted narratives. New clients use the classification-aware gateway. Request and response schemas for gateway/settings/policy are in `docs/gateway-v1.openapi.json`; registry and profile details are in WORKSPACE.md and ARCHITECTURE.md.

## Automatic privacy policy

- External API and subscription CLI calls are automatically and mandatorily masked. There is no `mask=false` request parameter or external-mask disable setting. Unknown optional fields never establish policy overrides.
- The whole assembled prompt, including purpose and instructions, crosses NextShield before any model call. Token mappings and restore credentials stay institution-local. Responses are restored locally and mappings are cleared best-effort; expiry is the backstop.
- `localMaskingEnabled` is an institution-level `nextai.manage` setting. False preserves the existing local-model behavior; true requires NextShield for local generation too. Existing saved settings missing this new property load as false, preserving local availability. An older settings PUT that omits the property preserves the current value; only an explicit manager-supplied true/false changes it.
- `generationEnabled=false` blocks new generation. `externalEnabled=false` blocks external leaf destinations, including Hybrid branches and legacy assistance. Disabling external access never disables mandatory masking on destinations that remain permitted.
- `CONFIDENTIAL` requires LOCAL; `RESTRICTED` is denied. Masking never reclassifies data. Hybrid destinations are checked before dispatch. If local masking is enabled but NextShield fails, local generation also stops rather than bypassing the configured policy.
- Shield outage, invalid/missing configuration, unknown tokens or failed restoration return an error. No unmasked external retry is allowed. Requests already transmitted cannot be recalled; setting changes govern new calls and subsequent leaf dispatches.
- Detection is incomplete. `review_required` is not a completed review, and reversible masking is not anonymity. Dynamic purpose/recipient approvals, multilingual detector validation and independent production review remain separate gates.

## Settings example

`GET /api/nextai/settings` returns the current values. A manager may PUT all fields; preserve the values returned by GET except for intentional changes.

```json
{"generationEnabled":true,"externalEnabled":false,"maxInputCharacters":16000,"maxOutputTokens":8192,"localMaskingEnabled":false}
```

Input limit: 1–16000 characters; output limit: 1–8192 tokens, bounded again by each request. Legacy assistance uses at most min(512, configured maxOutputTokens). For direct gateway generation supply module, purpose, classification, text, maxOutputTokens plus registered modelId and connectionId; consumer-route generation omits modelId/connectionId.

## Errors and retry

| Status | Handling |
| --- | --- |
| 400 | Invalid route/model pairing, forbidden classification, external disabled or configured limit; fix the request/policy rather than retrying blindly |
| 401 | Invalid/expired identity; refresh through NextID, never fall back to an anonymous or vendor-direct call |
| 403 | Missing operation role or institution scope; do not widen scope in the client |
| 429 | Gateway concurrency bound; bounded operator-defined retry, no automatic unmasked bypass |
| 503 | Provider/shield unavailable or failed restoration; preserve policy and use an explicitly approved local route or stop |

No idempotency key or duplicate-charge guarantee is implemented. Do not automatically retry a request that may already have reached a provider. No prompt/response/restore-key logging. End-to-end vendor, CLI and detector-quality validation remains distinct from synthetic unit tests.
