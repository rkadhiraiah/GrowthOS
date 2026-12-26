# GrowthOS — Engineering & Documentation Standards

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  

## 1. Git Workflow & Branching
- Default branch: `main` (protected — never commit unreviewed breaking changes directly in team workflows; use PRs).
- Feature branch naming: `feat/<module>-<short-desc>`, `fix/<issue>-<short-desc>`, `docs/<area>-<short-desc>`, `chore/<task>`.
- Commit messages: Conventional Commits (`feat(booking): prevent concurrent double booking`, `docs(adr): add minio eol decision`).
- Never commit `.env` files, API keys, credentials, private certs, or real customer PII dumps.
- Never force-push `main`, merge, deploy, or touch external accounts without explicit authorization.

## 2. Backend Standards (Java / Spring Boot)
- Follow module boundaries defined in [modules.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/modules.md) — enforced by Spring Modulith test.
- Constructor injection only (no field `@Autowired`).
- Separate HTTP DTOs (`record` types with Bean Validation) from JPA entities. Never expose JPA entities directly on REST responses.
- Consistent API error format: RFC 9457 **ProblemDetail** (`application/problem+json`) with `correlationId`, never leaking stack traces or SQL.
- Every business query must include `tenant_id` from `TenantContextHolder`.
- Flyway migrations are **immutable once merged** — always add a new `V<next>__description.sql` file.
- Use `BigDecimal` / minor integer units (`BIGINT` paise) for money; UTC `Instant` for persistence.

## 3. Frontend Standards (React / TypeScript)
- Strict TypeScript (`strict: true`, avoid `any`).
- Feature-folder structure matching backend modules (`src/features/<module>/`).
- Always include `tenantId` in TanStack Query keys; invalidate/clear cache on tenant switch.
- Use Tailwind CSS v4 tokens and accessible `shadcn/ui` primitives (WCAG AA contrast, keyboard focus rings, ARIA labels).
- Never render untrusted HTML/WhatsApp messages via `dangerouslySetInnerHTML`.
- Validate schema-driven dashboard layouts before saving or rendering.

## 4. API & Documentation Standards
- REST paths: `/api/v1/<plural-resource>`.
- Update OpenAPI annotations and keep `docs/` synchronized within the same PR whenever architecture, schema, or requirements change.
- Record non-trivial technical/licensing choices as a new ADR under `docs/architecture/decisions/`.

## 5. Definition of Done (All Stories)
- Acceptance criteria verified.
- Unit + relevant integration/isolation tests written and passing (no fabricated results).
- Spring Modulith boundary check passes (backend).
- Lint, format, and type-check pass (frontend/backend).
- No new secrets or critical CVEs introduced.
- Documentation / OpenAPI updated.
