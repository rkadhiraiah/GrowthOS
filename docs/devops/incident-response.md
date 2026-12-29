# GrowthOS Incident Response Runbook

## Severity Levels
- **SEV-1:** Service down, suspected cross-tenant data leak, unauthorized external spend/messaging.
- **SEV-2:** Degraded readiness probe, elevated error rate (`> 1%`), database connection exhaustion.
- **SEV-3:** Single non-critical integration failure, dead-letter job spike.

## Immediate Response Checklist
1. **Contain:** Keep `GROWTHOS_BROADCAST_LIVE_ENABLED=false` and `GROWTHOS_ADS_LIVE_ENABLED=false` if spend/messaging anomalies occur. Revoke affected sessions/tokens if credential exposure is suspected.
2. **Diagnose:** Capture `X-Correlation-Id` from failing responses; inspect structured JSON logs (`correlationId`), `/actuator/health/readiness`, and `audit_logs`.
3. **Database Recovery:** Run `infrastructure/scripts/restore-verify.ps1` against the latest verified `.dump` + `.sha256` into a clean isolated PostgreSQL 17 instance. Verify Flyway history and tenant counts before cutover.
4. **Application Rollback:** Run `infrastructure/scripts/rollback-staging.ps1 -PreviousImageTag <tag>` and confirm `/actuator/health/readiness` returns `UP`.
5. **Post-Incident:** Document timeline, root cause, RPO/RTO delta, and add regression test coverage before closing.
