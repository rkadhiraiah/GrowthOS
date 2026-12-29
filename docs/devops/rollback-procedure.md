# GrowthOS — Pilot Rollback Procedure (`v1.0.0-rc.1`)

## When to Trigger Rollback
- Readiness probe (`/actuator/health/readiness`) fails after deploy.
- Sustained `5xx` error rate `> 1%` or login/auth failure spike.
- Any suspected cross-tenant leak, rate-limit regression, or unintended external spend/messaging.

## 1. Immediate Application Rollback
```powershell
# Revert backend container to previously verified pinned image tag
./infrastructure/scripts/rollback-staging.ps1 -PreviousImageTag growthos-backend:<previous-tag>
```
Then verify:
1. `http://127.0.0.1:8088/api/v1/health` returns `UP`.
2. Backend container readiness check reports `healthy`.
3. `GROWTHOS_BROADCAST_LIVE_ENABLED` and `GROWTHOS_ADS_LIVE_ENABLED` remain `false`.

## 2. Database Recovery (When Schema/Data Is Affected)
> **Important:** Application image rollback does **not** automatically revert Flyway migrations. Keep schema changes backward-compatible (`expand -> migrate -> contract`).

```powershell
# 1. Verify backup integrity & restore into an isolated temporary PG 17 container first
./infrastructure/scripts/restore-verify.ps1 -BackupFile backups/<latest>.dump

# 2. Only after human sign-off, restore into target DB (stop backend first!)
docker compose -f infrastructure/docker/docker-compose.staging.yml stop backend
docker cp backups/<latest>.dump <pg-container>:/tmp/restore.dump
docker exec <pg-container> pg_restore -U growthos -d growthos_staging --clean --if-exists --no-owner /tmp/restore.dump
docker compose -f infrastructure/docker/docker-compose.staging.yml start backend
```

## 3. Post-Rollback Verification
- Confirm user login/logout, tenant workspace switch, CRM customer read, and booking creation succeed.
- Record incident timeline, root cause, RPO/RTO delta, and follow-up regression test.
