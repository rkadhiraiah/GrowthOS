# GrowthOS — Resource Allocation, Tuning & Disk Cleanup Guide

**Target Machine:** Intel Core i5-12500H · **16 GB RAM** · **50 GB Available Storage**  
**Document Status:** Approved Baseline v1.1 · **Date:** 2026-12-27

---

## 1. Container & Process Resource Budget

| Component | Default Active? | Memory Limit | CPU Cap | Disk Target |
| :--- | :---: | :---: | :---: | :---: |
| **PostgreSQL + `pgvector`** | **Yes** | `512m` (`shared_buffers=128MB`, `max_connections=50`) | `1.0` | <= 2 GB |
| **Spring Boot Backend (native)** | **Yes** | `-Xms128m -Xmx512m` | Shared | <= 0.5 GB (`target/`) |
| **Vite React Frontend (native)** | **Yes** | `~250–350 MB` (`NODE_OPTIONS=--max-old-space-size=512`) | Shared | <= 1 GB (`node_modules/`) |
| **Valkey (`--profile cache`)** | Optional | `128m` (`--maxmemory 96mb`) | `0.5` | < 100 MB |
| **RabbitMQ (`--profile broker`)** | Optional | `384m` | `1.0` | <= 300 MB |
| **Keycloak (`--profile auth`)** | Optional | `768m` (`-Xmx512m`) | `1.0` | <= 500 MB |
| **SeaweedFS (`--profile storage`)** | Optional | `256m` | `0.5` | <= 500 MB |
| **Prometheus + Grafana (`--profile observability`)** | Optional | `256m + 256m` | `0.5 + 0.5` | <= 500 MB (`retention=3d/256MB`) |
| **Ollama (`--profile ai`)** | Optional (solo) | `3072m` | `4.0` | <= 3 GB (1B–3B quantized model only) |

> **Golden Rule:** Keep **at most 1–2 optional profiles** running at once on a 16 GB laptop. Stop Ollama immediately after LLM testing.

## 2. Recommended WSL2 Cap (Windows + Docker Desktop)
Create or edit `C:\Users\<You>\.wslconfig` to prevent WSL2/Docker from monopolizing RAM:
```ini
[wsl2]
memory=4GB
processors=4
swap=2GB
```
Restart Docker Desktop (or run `wsl --shutdown`) after editing.

## 3. Application Logging & Build Cache Controls
- **Docker log rotation** (configured in `infrastructure/docker/docker-compose.yml`): `json-file` driver capped at `10m × 3 files` (max 30 MB per container).
- **Spring Boot dev logs** (`application-dev.yml` target): console JSON/pattern at `INFO` (`DEBUG` only for `com.growthos`); file logging capped via Logback `totalSizeCap=100MB`, `maxHistory=3`.
- **JVM dev launch flags:**
  ```powershell
  mvn -f services/backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=dev -Dspring-boot.run.jvmArguments="-Xms128m -Xmx512m -XX:+UseSerialGC"
  ```

## 4. Disk Cleanup Procedures (Run Weekly or If Free Disk < 15 GB)

```powershell
# 1. Inspect Docker disk consumption
docker system df

# 2. Remove stopped containers, unused networks, dangling images (SAFE — keeps DB volume!)
docker system prune -f

# 3. Remove unused build cache
docker builder prune -f

# 4. Reclaim unused pulled images (e.g., after stopping Ollama/Keycloak)
docker image prune -a -f

# 5. Clean Maven / target & npm build caches
mvn -f services/backend/pom.xml clean
Remove-Item -Recurse -Force apps/web/dist -ErrorAction SilentlyContinue
npm cache clean --force
```

> **Warning:** **Never** run `docker volume prune` or `docker compose down -v` unless you intentionally want to wipe your local PostgreSQL database (`postgres_data`). Back up first using [backup-restore.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/backup-restore.md).
