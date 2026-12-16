[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextAI

**NextLife module.**

![NextAI: Shared model and tool infrastructure](assets/module-cover.webp)

## Role in NextLife

Shared infrastructure for models and tools; it checks authorization and required approval before actions.

## Related modules

- [NextRole](https://github.com/human-centered-computing/nextrole/blob/main/README.md) · Defines who may do what and within which scope.
- [NextApproval](https://github.com/human-centered-computing/nextapproval/blob/main/README.md) · Records an authorized human decision for the reviewed project revision.
- [NextLog](https://github.com/human-centered-computing/nextlog/blob/main/README.md) · Records authorized operational and security events. A log does not prove human benefit.
- [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.md) · Specialized support built on NextAI; it organizes evidence and flags gaps or contradictions. It does not decide.

## Existing documentation

## Place in NextLife

![Shared model and tool infrastructure. Checks authorization and approval before acting.](assets/module-relationships.en.svg)

*Design relationships · Not evidence of live integration.*

## Related work · NextHuman / NextHumanAI / NextAI

NextAI provides shared access to models and tools and checks permissions and approval outside the model.

[Analysis](https://github.com/human-centered-computing/nextroadmap/blob/main/NextAI/ANALYSIS.md) · [NextHuman](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHuman/README.md) · [NextHumanAI](https://github.com/human-centered-computing/nextroadmap/blob/main/NextHumanAI/README.md) · [NextAgora: Collaboration criteria](https://github.com/human-centered-computing/nextagora/blob/main/NextDiscussion/human-centered-transformation-architecture/governance/digital-and-ai-governance/human-ai-oversight/NEXT-HUMAN-CRITERIA.md)

## Repository and module dependencies

- **Independent product repository:** [NextAI](https://github.com/human-centered-computing/nextai)
- [Framework repository catalog](https://github.com/human-centered-computing/nextlife-framework/blob/main/README.md)

**Related modules and repositories (design references; not proof of runtime integration):**

- [NextID](https://github.com/human-centered-computing/nextid) · [Framework specification](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextID/README.md)
- [NextRole](https://github.com/human-centered-computing/nextrole) · [Framework specification](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextRole/README.md)
- [NextAudit](https://github.com/human-centered-computing/nextaudit) · [Framework specification](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAudit/README.md)
- [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [Framework specification](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextDeveloper/README.md)

## Purpose

NextAI is the NextLife application workspace for responsible AI services, model access, prompts, and human-in-the-loop workflows.

## Architecture

Application-specific configuration, interfaces, and integrations belong here. Shared open-source Core components should remain independently versioned and be referenced through the central [Core catalog](https://github.com/human-centered-computing/nextlife-framework/blob/main/Core/README.md), rather than copied into this module.

## Existing work

The personal NextLife repository contains an [existing NextAI app workspace](https://github.com/muratdelen/NextLife/tree/main/apps/NextAI). It is a reference for later assessment and migration; **its source code and configuration have not been copied here**. Review dependencies, licenses, privacy, and secrets before any migration.

**Status:** Documentation scaffold only; this repository does not yet contain the migrated application implementation.

## NextDeveloper integration

NextDeveloper initially owns its provider-neutral execution contract and provider-specific adapters. NextAI is the future shared AI integration service; avoid duplicating provider contracts or coupling the factory to Codex or another model. Enforce capability, data classification, cost and access policies outside prompts.

## 2026-12-01 local pilot

ASSIST-only gateway, with no executed actions. An explicitly approved provider/model is required before any content leaves the service. This deployment has no configured model, as requested; manual work continues. Generated drafts require human selection/review and never submit owner scores or closure consent. See [implementation boundary and Docker commands](IMPLEMENTATION.md). Earlier framework planning remains historical; independent production review is pending.

## Central AI management pilot — 2026-12-02

Providers, Models and Connections now have a persistent backend registry and a
NextLife management UI at `/nextai`. Supported transports are OpenAI/Gemini/Anthropic
API, Codex CLI, Gemini CLI, Ollama/Local and a bounded Hybrid fallback.
The other five management menus are planned. Existing content and assistance routes
are retained. New connections are created disabled and unapproved in the UI.

Read the [architecture, deployment and security notes](docs/ARCHITECTURE.md) and
[provider-neutral gateway v1 contract](docs/gateway-v1.openapi.json). Build/test:
`mvn -f backend/pom.xml test`; CLI bridge unit tests:
`python3 -m unittest discover -s workers -p 'test_*.py'`.
Management requires the NextID `nextai.manage` role in addition to the usual
institution scope; no roles or live providers are granted automatically.

The gateway is text-only and requires human review. Registry storage is single-instance;
production audit/history, verified billing, quotas, live provider/CLI smoke tests and
migration of all consumers remain outstanding. CLI worker isolation and token/secret
provisioning require deployment configuration. No production deployment was performed.

## NextDeveloper central routing

NextDeveloper now routes every live AI selection through the NextAI catalog and
gateway with an institution-scoped, expiring workload token. Direct and mock fallback
are disabled in production. Local Qwen and Codex were tested through NextAI. Gemini
CLI is disabled because Google rejects the installed subscription client; cloud API
connections still need keys. See [architecture](docs/ARCHITECTURE.md).

## Workspace — 2026-12-05

Dashboard, Agents, Usage and Settings are implemented with persistent text profiles, gateway measurements and operator limits. See [workspace contracts](docs/WORKSPACE.md).

## NextShield local privacy boundary (pilot, code review only)

The proposed [NextShield integration](docs/NEXTSHIELD-INTEGRATION.md) adds local reversible tokenization before remote gateway/CLI and legacy assistance model calls, with local restoration of responses. Missing NextShield configuration fails closed for external provider paths. The original CONFIDENTIAL(local only)/RESTRICTED(deny) policies are unchanged. This branch is not evidence of a production rollout or complete personal-data recognition. [NextRoadMap analysis](https://github.com/human-centered-computing/nextroadmap/tree/main/NextShield).

## NextLife integration — local pilot

NextLife exposes this module at `/nextshield`, through its shared shell and four-language UI. Browser API requests use a NextID RS256 access token with audience `nextshield-api`, the configured `institution_id` and the exact `nextshield.view` role. Configure `NEXTSHIELD_ISSUER`, `NEXTSHIELD_JWKS_URL` and `NEXTSHIELD_INSTITUTION_ID`. Service-token access remains available only for trusted NextAI calls. Sessions are bound to their authenticated owner, including encode reuse, decode and deletion; a different user or service cannot restore a user session even with its capability. No service secret is shipped to the NextLife browser. See the pinned deployment in [NextConfig](https://github.com/human-centered-computing/nextconfig/tree/main/harran.edu.tr/NextShield). This remains an incomplete text-detection pilot; no production approval is implied.

## API documentation portal and privacy policy

Module API and guide snapshots are available at `/nextdeveloper/<module-id>`, for example `/nextdeveloper/nextai`; `/nextdeveloper/docs` lists all institution modules. NextRoadmap links each module to its documents. The portal shows committed source revisions, original-language fallback, local downloads and an explicit notice when no API contract is published. It does not execute examples or grant API permissions. NextAI external masking is mandatory; institution-local masking is a management setting. Pause, external access and size controls also govern legacy assistance. See [API usage](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).


### Built-in connection definitions

On a fresh registry, NextAI seeds OpenAI API, Google Gemini API, Anthropic Claude API,
Ollama, llama.cpp, Codex CLI, Gemini CLI, and a hybrid example. Existing registries
and explicitly configured route files are not overwritten. The environment values
`NEXTAI_SECRET_OPENAI`, `NEXTAI_SECRET_GEMINI`, and `NEXTAI_SECRET_ANTHROPIC` are
the only provider-specific credentials needed for the built-in API definitions.
They are never written to the registry. Keep institution-level external access
and privacy controls enabled as required; credential availability alone does
not authorize data to leave NextLife.

The packaged local connections only become available when the operator allows
their exact service endpoints in `NEXTAI_LOCAL_ENDPOINTS`. CLI and hybrid entries
remain off until an operator configures and approves them. A catalog entry is not
a provider-health assertion. Set `NEXTAI_SEED_DEFAULTS=false` for a blank registry.

### Read-only local provider discovery

Discovery is off by default. Operators may set `NEXTAI_DISCOVERY_ENABLED=true`
with the existing `NEXTAI_LOCAL_ENDPOINTS` allowlist to query metadata from the
supported local Ollama or llama.cpp services. The service accepts no arbitrary
inventory URL, redirects, or proxy; it bounds metadata responses and records
model IDs and observation times, not prompts, completions, credentials, or
approval. `GET /api/nextai/discovery` and
`GET /api/nextai/discovery/connections` require institutional NextAI view access.
A connection marked `NEEDS_SYNTHETIC_TEST` is configured, not verified.
This change does not turn on a provider or auto-approve a desktop connection.

The desktop subscription `/v1/execute` transport accepts only an explicit port
and expected local hostname/path. The bridge must separately authenticate the
caller; inventory/configuration output is not evidence of subscription sign-in
or model identity. No deployment settings are changed by this feature.
