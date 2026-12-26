## Summary
<!-- Briefly describe what changed and linked backlog/requirement IDs (e.g., GOS-001, NFR-001). -->

## Checklist
- [ ] Module boundaries respected (Spring Modulith check passes if backend changed)
- [ ] `tenant_id` isolation enforced and tested (`NFR-001`)
- [ ] Idempotency / concurrency / retry rules verified where applicable (`NFR-002`–`004`)
- [ ] Core business functions still work with AI disabled (`NFR-007`)
- [ ] Sensitive actions gated & audited (`NFR-005`, `NFR-008`)
- [ ] Zero secrets committed; mock adapters used for local tests (`NFR-009`)
- [ ] Tests executed honestly (unit / Testcontainers / mock / E2E clearly labeled)
- [ ] Docs / OpenAPI contract updated if behavior or schema changed
