# NextShield ↔ NextAI protected outbound pilot

Status: **code review / integration test required; not deployed**.
Source: [NextShield prototype](https://github.com/human-centered-computing/nextlife-framework/tree/feature/nextshield-pilot/NextShield).
Architecture and security gates: [NextRoadMap NextShield](https://github.com/human-centered-computing/nextroadmap/tree/main/NextShield).

## Runtime flow
1. NextID and NextAI existing role/institution checks authorize the user or workload.
2. The existing NextAI classification policy is checked **before** tokenization: RESTRICTED denied, CONFIDENTIAL local-only; PUBLIC and INTERNAL may use an approved remote model.
3. For external/CLI transports, NextAI submits its entire constructed prompt (including task purpose and module metadata) over the *institution-private network* to NextShield.
4. NextShield holds an expiring in-memory `session_id` + `restore_key` mapping and returns only a masked prompt.
5. NextAI calls an approved remote model with **only the masked prompt**; after reply, the local NextShield `/restore` endpoint reconstructs the output. Remote API calls never receive session credentials.
6. The mapping is deleted best-effort after each call; 15-minute expiry is a secondary protection.
7. Missing configuration, failed NextShield, unresolved placeholders or failed restoration trigger a 503. External model calls do not fall back to direct unmasked requests.

The legacy `/voice/suggest` and `/assist` paths now use the same NextShield boundary. Local `Registry.Transport.LOCAL` gateway generation remains under its existing authorization and data-classification policy without routing through NextShield.

## Configuration and deploy order
1. Provision a **separate private** NextShield instance on the shared NextLife ingress network; set its `NEXTSHIELD_SERVICE_TOKEN` to a random 32+ character value.
2. Give NextAI the **same** secret via a private secret injector (NOT Git); set `NEXTSHIELD_URL=http://hcc-nextshield-api:8188`. Supply `NEXTSHIELD_SERVICE_TOKEN` only to these trusted containers.
3. Bind the NextShield UI to loopback for development; expose a user interface only via NextID/OIDC-authorized BFF with per-user/per-institution scope. Browser users must not receive the shared service token.
4. Stage both builds, run synthetic canary tests and inspect actual outbound requests on all vendor adapters and hybrid/CLI paths. Do not promote a deployment until tests and human-security review pass.

## Current limitations and gaps
- The current NextShield service is **rule-based and not complete**. Its `review_required=true` field is a disclosure, not a claim that a human already checked it. Automated cloud calls are **not approved for sensitive real-world personal narratives** until reviewed detector coverage, human approval and policy are implemented.
- Some content may remain identifiable through semantic context even if direct identifiers are tokenized.
- The shared service secret is **not** a production multi-tenant authentication model; NextID/NextRole BFF and tenant-isolated vault remain required.
- No production deploy, vendor traffic smoke test, Java 25 Maven build, formal DPIA or penetration test is evidenced by this code-only branch.
- Do not switch CONFIDENTIAL or RESTRICTED content to PUBLIC/INTERNAL merely to use cloud masking.

## Local test commands
```sh
# In NextShield standalone source:
python -m unittest discover -s tests -v

# In NextAI:
mvn -f backend/pom.xml test
```
