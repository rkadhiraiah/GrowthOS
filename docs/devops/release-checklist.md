# GrowthOS Pilot Release Checklist

- [ ] `mvn -f services/backend/pom.xml -B clean package` passes (all unit, Modulith, and PG 17 Testcontainers tests green)
- [ ] `npm --prefix apps/web run typecheck`, `test`, and `build` pass
- [ ] `npm --prefix tests/e2e run test:e2e` passes (all 9 Chromium E2E specs against isolated PG 17)
- [ ] `npx --yes @redocly/cli@latest lint docs/architecture/openapi.yaml` reports `0 errors`
- [ ] Both `docker-compose.yml` and `docker-compose.staging.yml` validate cleanly
- [ ] Local Gitleaks scan and GitHub Actions CI pass with `0 leaks`
- [ ] `backup-db.ps1` + `restore-verify.ps1` executed cleanly against latest schema (`V1`–`V9`)
- [ ] `GROWTHOS_ENCRYPTION_KEY`, `POSTGRES_PASSWORD`, and `FRONTEND_ORIGIN` configured outside Git
- [ ] `growthos.broadcast.live-enabled=false` and `growthos.ads.live-enabled=false` confirmed unless explicitly approved
- [ ] Rollback image tag recorded prior to deployment
