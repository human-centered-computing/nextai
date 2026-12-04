# Local implementation pilot — 2026-12-01

ASSIST-only gateway, with no executed actions. An explicitly approved provider/model is required before any content leaves the service. This deployment has no configured model, as requested; manual work continues. Generated drafts require human selection/review and never submit owner scores or closure consent.

Java 21 / Spring Boot uses the same pinned build/security foundation as NextVoice. Core license text and framework specification remain unchanged. NextID issuer, audience and institution are mandatory. API paths are `/api/nextai/`; health is `/actuator/health`. Private credentials and generated runtime files stay outside Git.

Institution deployment from NextConfig:
```sh
bash harran.edu.tr/NextAI/run.sh up -d --build
```
Independent product build is `docker build -t hcc/nextai:local .`; `bash run.sh up -d --build` uses compose.yaml with explicit private database/issuer/institution/network variables. API ports are loopback-bound and NextLife provides the common menu at `/nextai`. Do not remove volumes during upgrades. See NextRoadmap NextVoice/LIFECYCLE-IMPLEMENTATION.md for final source/test evidence.

Provider compatibility reference: https://developers.openai.com/api/reference/resources/chat . Compatibility does not select OpenAI or authorize a provider/model. Requests have bounded content/output/time and never contain tools or target-action credentials. Human/ethics escalation remains an institutional workflow; this pilot does not claim autonomous operation.

## Central management extension — 2026-12-02

The single-provider pilot described above remains as a compatibility path. The new
registry, gateway and management UI are described in [ARCHITECTURE.md](docs/ARCHITECTURE.md).
The gateway adds classification enforcement and independent provider/model/connection IDs.
No provider credentials, live models or production deployment have been configured.

## Workspace sections — 2026-12-05

Dashboard, persistent text agent profiles, gateway usage and operator settings are
implemented and deployed to the existing NextAI API and NextLife UI only. See
[workspace contract](docs/WORKSPACE.md) and [validation](docs/VALIDATION.md).
