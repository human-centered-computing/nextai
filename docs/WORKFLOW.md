# NextAI · Text gateway and privacy boundary

[English](WORKFLOW.md) · [Türkçe](WORKFLOW.tr.md) · [Module page](../README.md)

Documented local text pilot, not production privacy assurance. The gateway returns a draft; it never turns model text into an executed action.

![Workflow stages and stop condition](../assets/workflow.en.svg)

## Algorithm

1. **Select an approved route.** Discover configured provider routes. Verify NextID token, institution scope and the precise NextAI role for the requested operation.
2. **Check classification and policy.** Reject restricted content. Allow confidential content only on a local route. Verify enabled generation and the route's appropriate approvals and limits.
3. **Protect text before dispatch.** External requests require NextShield tokenization. If the required privacy check fails, stop; do not retry unmasked. Use local masking where configured.
4. **Run the configured model.** Send only through the selected authorized adapter. If tokenized, restore only through the local privacy boundary and reject failed restoration.
5. **Return a reviewable draft.** Return actual routing metadata and a request ID. No action is executed and a human reviews the output.

## Stop conditions

Catalog readiness is not a live provider health result. Unknown mask tokens, unavailable NextShield, and failed restoration must not result in unmasked retry; do not expose the private inputs or mapping in evidence.

## Acceptance criteria (proposed checks)

- Synthetic wrong institution or role is denied before model execution.
- With a required shield unavailable, a synthetic request stops without provider traffic.
- A valid synthetic output is labeled for human review and records the actual route without logging raw content.

This documentation change does not claim a runtime check or a deployment.

## Sources and scope

- Reviewed `main` commit: `79c95c3f61680065e682ea0a1bd710ee786ad193`.
- [API usage and privacy policy](API-USAGE.md)
- [Architecture](ARCHITECTURE.md)
- [Gateway v1 contract](gateway-v1.openapi.json)
