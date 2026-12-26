# GrowthOS — Backup & Restore Strategy

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**MVP Targets:** RPO <= 24 hours · RTO <= 2 hours · Zero-cost tooling (`pg_dump` / `pg_restore` + encryption)

---

## 1. What Must Be Backed Up
1. **PostgreSQL database (`growthos`)** — primary source of truth (tenants, CRM, consents, bookings, conversations, outbox, audit logs, AI approvals/embeddings).
2. **Encrypted environment secrets** — `ENCRYPTION_MASTER_KEY` (stored separately in a password manager/vault; **losing this key makes stored provider tokens unrecoverable**!).
3. **Uploaded media (when enabled)** — S3/local directory snapshot synced incrementally.

*Not required to back up:* Rebuildable Docker images, Maven/npm caches, ephemeral Valkey cache.

## 2. Zero-Cost Automated Backup Commands

### Create Compressed Logical Backup (`pg_dump` Custom Format)
```powershell
New-Item -ItemType Directory -Force backups | Out-Null
$ts = Get-Date -Format "yyyyMMdd-HHmmss"
docker exec growthos-postgres pg_dump -U growthos -d growthos -Fc -f /tmp/growthos.dump
docker cp growthos-postgres:/tmp/growthos.dump "backups/growthos-$ts.dump"
docker exec growthos-postgres rm -f /tmp/growthos.dump
```
- **Encryption (staging/prod):** Encrypt every `.dump` file before storing off-host (e.g., `age` or `gpg --symmetric --cipher-algo AES256`) and upload to a separate free/low-cost bucket or encrypted cloud drive.
- **Retention (disk-safe for 50 GB laptop):** Keep last **7 daily** dumps locally; rotate older dumps automatically.

### Full Restore Into Clean Database (`pg_restore`)
```powershell
docker cp "backups/growthos-<timestamp>.dump" growthos-postgres:/tmp/restore.dump
docker exec growthos-postgres pg_restore -U growthos -d growthos --clean --if-exists --no-owner /tmp/restore.dump
docker exec growthos-postgres rm -f /tmp/restore.dump
```

## 3. Restore Verification Drill (Mandatory Before Pilot — Sprint 11)
1. Start a fresh temporary PostgreSQL container (or test DB name `growthos_restore_check`).
2. Restore the latest encrypted off-host dump.
3. Verify row counts on `tenants`, `customers`, `consent_records`, `bookings`, and `audit_logs`.
4. Confirm Flyway schema history table matches the deployed release version.
5. Record drill date, elapsed RTO, and any issues in the release log.
6. Drop the temporary verification DB to reclaim disk space.

## 4. Storage Safety Warning
Keep backups **separate** from the primary PostgreSQL host/volume (`postgres_data`). On the 50 GB dev laptop, prune `backups/` regularly so old dumps never exhaust disk space.
