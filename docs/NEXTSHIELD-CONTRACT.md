# NextAI / NextShield web-service contract

NextAI and NextShield have separate runtime and storage. NextAI uses the internal NextShield HTTP API; the model provider never receives the session identifier or restore key. Authentication and the NextAI action and institution scope are checked before model generation.

- Mask: HTTP 200 with a JSON object containing non-empty strings for masked text and bounded URL-safe session credentials, plus the literal JSON boolean `review_required: true`. Missing or malformed fields stop the request before an external model is called.
- Restore: HTTP 200 with a JSON object containing non-empty restored text and an explicit empty `unresolved_tokens` array. An invalid response does not return a model draft to the caller.
- Failures report the stable `nextshield_unavailable` status, without sending raw inputs or session credentials to clients or logs. Contract tests use a loopback HTTP server with synthetic data; they do not connect to a real provider.
