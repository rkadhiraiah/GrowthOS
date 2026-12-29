# GrowthOS Pilot Release Checklist (`v1.0.0-rc.1`)

## Automated & Local Technical Gates
- [x] `mvn -f services/backend/pom.xml -B clean package` passes (**64/64** unit, Modulith, PG 17 Testcontainers)
- [x] `npm --prefix apps/web run typecheck`, `test` (**18/18**), and `build` pass
- [x] `npm --prefix tests/e2e run test:e2e` passes (**10/10** Chromium E2E incl. `sprint12-pilot-journey.spec.ts`, `57.9s`)
- [x] `npx --yes @redocly/cli@latest lint docs/architecture/openapi.yaml` reports `0 errors` (290 warnings)
- [x] Both `docker-compose.yml` and `docker-compose.staging.yml` validate cleanly (`BACKEND_PORTS=0`, `PG_PORTS=0`)
- [x] `SEC-S11-08` fixed & verified (`TrustedClientIpResolver`, `nginx -t`, live header-overwrite echo test)
- [x] `backup-db.ps1` + `restore-verify.ps1` executed cleanly against latest schema (`V1`–`V9`)
- [ ] Remote GitHub Actions CI & Gitleaks confirmed green on PR branch (after push authorization)
- [ ] Container CVE scan (`Trivy`) added & green before public internet GA

## Pre-Deployment Pilot Environment Checks
- [ ] `GROWTHOS_ENCRYPTION_KEY`, `POSTGRES_PASSWORD`, and `FRONTEND_ORIGIN` configured outside Git
- [ ] HTTPS certificate provisioned & `SESSION_COOKIE_SECURE=true` enabled for non-localhost access
- [ ] `growthos.broadcast.live-enabled=false` and `growthos.ads.live-enabled=false` confirmed unless explicitly approved
- [ ] Rollback image tag recorded prior to deployment
- [ ] Written participation & data-processing consent collected off-repo for each pilot business (`0 / 5` yet)
