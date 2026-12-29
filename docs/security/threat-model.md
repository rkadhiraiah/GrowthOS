# GrowthOS — Threat Model (STRIDE Baseline)

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Methodology:** STRIDE applied to multi-tenant SaaS, messaging webhooks, Meta Ads, and Agentic AI.

---

## 1. Trust Boundaries

1. **Untrusted Internet -> API Edge:** Browser SPA, mobile browsers, bots.
2. **External Webhooks -> Messaging Ingress:** Meta WhatsApp webhooks (must verify HMAC signature on raw bytes).
3. **Tenant A <-> Tenant B (Logical Multi-Tenancy):** Shared PostgreSQL, Valkey, RabbitMQ, S3 prefixes, `pgvector` embeddings.
4. **LLM / Agent Context <-> Business Engine:** Customer messages and retrieved docs are untrusted data; AI outputs are untrusted proposals.
5. **GrowthOS -> External Paid APIs:** Meta WhatsApp Cloud API, Meta Ads API, Cloud LLM APIs (financial spend & rate-limit boundaries).

## 2. Prioritized Threats & Mitigations

| ID | STRIDE | Threat | Impact | Mitigation Controls | Verification |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **T-01** | I / E | **Cross-tenant IDOR / data leak** (spoofed `tenant_id` header/body/UUID) | Critical | Server-side `TenantContext` from verified JWT/webhook only; composite `(tenant_id, id)` FKs; PG RLS (S11); repository guardrails. | Automated cross-tenant integration tests |
| **T-02** | S / T | **Forged WhatsApp webhook** triggering fake bookings or opt-out manipulation | High | Constant-time `X-Hub-Signature-256` verification on raw request body; reject missing/bad sig with 401; log security alert. | Tampered webhook signature test |
| **T-03** | E / T | **Prompt injection via WhatsApp text** causing unauthorized tool execution or PII dump | Critical | Untrusted data delimiters; tool allowlists; server-side `tenant_id` binding; `PolicyEngine`; mandatory human approval for `L2+`; output scrubbing. | Red-team prompt-injection eval suite |
| **T-04** | I | **Cross-tenant RAG / pgvector memory leakage** | Critical | Mandatory non-null `tenant_id` predicate in `MemoryService` queries; test fixtures asserting zero bleed. | Vector isolation integration test |
| **T-05** | E / R | **Unauthorized ad spend or unapproved bulk broadcast** | Critical | Approval gate (`approval_requests` signed by `BUSINESS_OWNER`); hash check on budget/recipient payload; immutable audit log. | Negative API tests without approval token |
| **T-06** | T / R | **Double-booking race condition / webhook replay** | Medium | Idempotency keys (`provider_message_id`, booking `idempotency_key`); atomic slot capacity lock/constraint in PostgreSQL. | Concurrent booking & replay tests |
| **T-07** | I | **Leaked provider secrets / credentials** (Git, logs, API responses) | Critical | AES-256-GCM envelope encryption at rest; masked DTOs; log redaction; CI secret scanning (Gitleaks). | CI secret scan + DB dump inspection |
| **T-08** | D | **Webhook burst / LLM budget exhaustion (noisy neighbor)** | High | `ApiRateLimitFilter` + `InMemoryRateLimiter` (`30/min` auth, `600/min` API, `429` + `Retry-After` + Micrometer counter; Valkey/Redis interface ready for multi-replica); bounded AI timeouts & monthly token caps. | `InMemoryRateLimiterTest`, `Sprint11SecurityHardeningIntegrationTest` |
| **T-09** | T / I | **Malicious media upload** (executable/XSS SVG/oversized file) | Medium | Allowlist MIME/extension + magic-byte check; max size limit; S3 private buckets with short-lived pre-signed URLs; `Content-Disposition: attachment`. | Disallowed upload test (400/415) |
| **T-10** | S | **Broken JWT / dev auth profile accidentally enabled in prod** | Critical | Spring `@Profile({"local", "test"})` guards + startup fail-fast assertion if dev auth is active under `prod`; RS256 validation via Keycloak. | Profile guard startup test |
| **T-11** | R | **Unsolicited spam / ignored `STOP` opt-out** | High | Mandatory consent filter at both preview and send time; instant `STOP` handler cancels pending queue items. | Opt-out broadcast exclusion test |

## 3. Residual Risks & Ongoing Review
- Review threat model before enabling any live Meta Ads write/activate endpoint, any `L3/L4` agent autonomy, or any third-party plugin/connector.
- Run dependency CVE scans (OWASP Dependency-Check / Trivy / `npm audit`) on every release build.
