# GrowthOS — CI/CD Pipeline Architecture

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Preferred Self-Hosted Runner:** **Woodpecker CI 3.20.x** (Apache-2.0, lightweight container-native) — Jenkins LTS (MIT) supported as an enterprise alternative.

---

## 1. Delivery Lifecycle

```text
PLAN -> REQUIREMENTS -> DESIGN -> DEVELOP -> CODE REVIEW
  -> STATIC ANALYSIS -> UNIT TEST -> INTEGRATION TEST -> SECURITY SCAN
  -> BUILD (OCI) -> CONTAINER SCAN -> STAGING DEPLOYMENT
  -> END-TO-END TEST -> RELEASE APPROVAL (MANUAL GATE)
  -> PRODUCTION DEPLOYMENT -> MONITORING -> FEEDBACK
```

## 2. Pipeline Stages & Quality Gates

| Stage | Checks / Commands | Failure Policy |
| :--- | :--- | :--- |
| **1. Validate & Secret Scan** | Gitleaks / secret detection, branch/commit checks, license check | Hard block |
| **2. Static Analysis & Lint** | Backend: Checkstyle/Spotless + SpotBugs · Frontend: ESLint + `tsc --noEmit` | Hard block |
| **3. Unit & Architecture Tests** | Maven `test` (JUnit, Mockito, Spring Modulith `verify()`) · Frontend `vitest` | Hard block |
| **4. Integration & Isolation Tests** | Testcontainers (PostgreSQL+pgvector, RabbitMQ, Valkey), Flyway clean migration, cross-tenant suite, AI mock eval suite | Hard block |
| **5. Dependency Security Scan** | OWASP Dependency-Check / Trivy FS + `npm audit --audit-level=high` | Block on High/Critical (documented waiver only) |
| **6. Reproducible Build** | Multi-stage OCI images tagged with `<semver>-<git-sha>` (never deploy `:latest` to prod) + SBOM (Syft) | Hard block |
| **7. Container Scan** | Trivy image scan | Block on Critical/High fixable CVEs |
| **8. Staging Deploy & E2E** | Auto-deploy to staging on `main` -> health probe -> Playwright E2E + smoke tests | Auto-rollback on failure |
| **9. Release Approval** | **Mandatory manual human approval** before production promotion | Hard gate |
| **10. Production Deploy** | Rolling restart + Flyway expand/contract migration -> smoke checks -> Prometheus watch | Rollback on error spike |

## 3. Repository Hygiene Requirements
- Secret-free repository: CI injects credentials via protected runner secrets / Vault / KMS.
- Environment-specific config exclusively via env vars / Spring profiles (`local`, `test`, `staging`, `prod`).
- Never skip Flyway validation; migrations must be backward-compatible across rolling deploys (expand -> migrate -> contract).

## 4. Implemented GitHub Actions Workflow (`.github/workflows/ci.yml`)
- Triggers on `main`, `feature/**`, and pull requests targeting `main` with **job-level least-privilege `permissions`**.
- **Backend job:** `mvn -B clean package` (compiles `--release 21`, runs unit, Spring Modulith, and PG 17 Testcontainers suites) and uploads the repackaged JAR artifact.
- **Frontend job:** `npm ci`, `npm audit --audit-level=high || true` (advisory until triage gate enabled), `typecheck`, Vitest, `vite build`, and uploads `apps/web/dist`.
- **Infra & contract validation:** Redocly OpenAPI lint (`docs/architecture/openapi.yaml`) and `docker compose config --quiet` for both `docker-compose.yml` and `docker-compose.staging.yml`.
- **Secret scanning:** Gitleaks check (note: remote Actions execution pending push authorization).
