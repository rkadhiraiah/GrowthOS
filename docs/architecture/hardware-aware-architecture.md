# GrowthOS — Hardware-Aware Architecture

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Target Dev Machine:** Intel Core i5-12500H · **16 GB RAM** · **50 GB Available Storage**  
**Budget:** ₹0 software licenses · ₹0 cloud hosting during MVP · mock external APIs

---

## 1. Design Strategy for Constrained Hardware

On a 16 GB RAM / 50 GB disk workstation running Windows + IDE + browser, launching PostgreSQL + RabbitMQ + Valkey + Keycloak + MinIO/S3 + Prometheus + Grafana + Ollama simultaneously would exhaust memory and swap heavily.

Therefore, GrowthOS uses **progressive, profile-activated infrastructure** behind clean Spring interfaces:

| Capability | Lightweight Default (`dev` profile) | Optional Heavy Profile (Enable Only When Needed) | Spring Abstraction |
| :--- | :--- | :--- | :--- |
| **Database** | **PostgreSQL + `pgvector` container** (`mem_limit: 512m`) | Same (single DB, shared logical multi-tenancy) | Spring Data JPA / Flyway |
| **Event Bus / Retries** | **PostgreSQL transactional outbox + `@Scheduled` poller** (0 extra RAM!) | `--profile broker` -> RabbitMQ (`mem_limit: 384m`) | `DomainEventPublisher` port |
| **Caching / Rate Limit** | **In-memory Caffeine + Bucket4j** (0 extra RAM!) | `--profile cache` -> Valkey (`mem_limit: 128m`) | Spring `CacheManager` / `RateLimiter` port |
| **Authentication** | **Built-in dev JWT profile** *(hard-blocked in `prod`)* (0 extra RAM!) | `--profile auth` -> Keycloak (`mem_limit: 768m`) | Spring Security OAuth2 Resource Server |
| **Object Storage** | **Local filesystem directory** (0 extra RAM!) | `--profile storage` -> SeaweedFS / RustFS (`mem_limit: 256m`) | `ObjectStoragePort` |
| **AI / LLM Inference** | **`MockModelProvider`** (deterministic, 0 extra RAM!) | `--profile ai` -> Ollama tiny model (`mem_limit: 3g` — run solo!) or cloud BYOK | `ModelProvider` (Spring AI) |
| **Observability** | **Structured console logs + `/actuator/metrics`** (0 extra RAM!) | `--profile observability` -> Prometheus + Grafana (`mem_limit: 512m` combined) | Micrometer / OpenTelemetry |
| **Orchestration** | **Direct native processes / Docker Compose** | **No Kubernetes for MVP** | OCI-ready Dockerfile |

## 2. Default Local Memory Footprint (Runs Smoothly on 16 GB RAM)

```text
OS + Windows + Desktop               ~4.5 GB
IDE (VS Code / IntelliJ)             ~2.0–3.0 GB
Browser (few tabs)                   ~1.5 GB
Docker Desktop / Engine (WSL2 cap)   ~2.0 GB  (only PostgreSQL 512m active!)
Backend (Spring Boot, -Xmx512m)      ~0.6–0.8 GB
Frontend (Vite dev server)           ~0.3 GB
─────────────────────────────────────────────────
Total Typical Active Usage           ~10.9–12.1 GB  (leaves ~4–5 GB headroom!)
```

> **Tip:** Set WSL2 memory cap (`%USERPROFILE%\.wslconfig`) to `memory=4GB` (or `3GB` if using IntelliJ) so Docker Desktop never grabs half your RAM.

## 3. Storage Budget Plan (50 GB Available Disk)

| Category | Target Cap | Control Mechanism |
| :--- | :---: | :--- |
| Docker images & volumes (PG default only) | <= 6 GB | Pull alpine/slim tags; prune unused images; avoid multi-GB LLM models unless testing AI |
| Maven local repo (`~/.m2`) | <= 3 GB | Single Spring Boot BOM line; periodic cleanup |
| Node / npm cache (`node_modules` + cache) | <= 2 GB | Single `apps/web` package; `npm cache clean --force` |
| Target build artifacts & logs | <= 1 GB | Log rotation (`max-size: 10m`, `max-file: 3`), rolling app log cap |
| Optional single Ollama small model (e.g., 1B–3B quantized) | <= 3 GB | Only download if testing local real LLM; remove after test |
| OS / swap / headroom buffer | >= 30 GB | Keep >= 10–15 GB free for Windows stability & builds |

## 4. Production Profile Parity (Free-Tier / Low-Cost VPS)
- Switching from `dev` to `prod` activates strict OAuth2/OIDC JWT validation, disables mock adapters and dev endpoints via `@Profile({"dev", "test"})` plus a startup fail-fast guard, enforces HTTPS headers, and allows plugging in Valkey/RabbitMQ/S3/Keycloak/external LLM **independently** only when actual pilot load justifies them.
- Core business operations (`GOS-001`–`GOS-009`, `GOS-012`) **never require** RabbitMQ, Valkey, S3, Ollama, or paid AI APIs to run.
