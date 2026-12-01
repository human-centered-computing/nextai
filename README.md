# NextAI

[English](README.md) · [Deutsch](README.de.md) · [Türkçe](README.tr.md) · [العربية](README.ar.md)

> This private repository is initialized from the Framework specification. Implementation, release and operational readiness require separate review. The original Framework material and history are preserved.
>
> [Source specification](https://github.com/human-centered-computing/nextlife-framework/blob/main/NextAI/README.md) · [Planning and analysis](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAI)

> **Localization standard:** English is the canonical and fallback language; German, Turkish and Arabic are selectable translations. See [HCC policy](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md#10-multilingual-and-universal-design).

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
