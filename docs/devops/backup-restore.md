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

## 3. Restore Verification Drill (Verified — Sprint 11, 2026-12-29)
Automated via `infrastructure/scripts/backup-db.ps1` and `infrastructure/scripts/restore-verify.ps1`:
1. Starts an ephemeral `pgvector/pgvector:pg17` container (`--rm`, `--memory=512m`) and waits for TCP readiness (`pg_isready -h 127.0.0.1` + double `SELECT 1` to avoid Docker `initdb` restart races).
2. Verifies `.sha256` manifest integrity before calling `pg_restore --clean --if-exists --no-owner`.
3. Enforces strict exit-code checks and numeric verification on `flyway_schema_history` (`success = TRUE`) and `tenants`.
4. **Measured Sprint 11 Drill Result (Isolated PG 17, `V1`–`V9` + 1 seeded tenant):**
   - Dump format/size: custom-format `pg_dump -Fc`, **`233,195 bytes`** (`227.7 KiB`)
   - SHA-256 verified: `6e3346c37c45986972ac0d1945b7274f1967d138707ecd5daa1ebdcc21ef157d`
   - Restored state: **`flyway_applied=9`**, **`tenants=1`**, **`elapsed_ms=6730` (~6.7 s RTO for empty/baseline DB)**
   - Temporary container & dump cleaned up automatically.

## 4. Storage Safety Warning
Keep backups **separate** from the primary PostgreSQL host/volume (`postgres_data`). On the 50 GB dev laptop, prune `backups/` regularly so old dumps never exhaust disk space.
