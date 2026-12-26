# GrowthOS — System Architecture Overview

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Architecture Style:** Lightweight Modular Monolith (Spring Boot + Spring Modulith)  
**Hardware Baseline:** Intel Core i5-12500H · 16 GB RAM · 50 GB storage — see [hardware-aware-architecture.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/hardware-aware-architecture.md)

---

## 1. Three-Engine Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients & Channels"]
        WEB["apps/web (React + TS + Vite)"]
        CUST["Customers (WhatsApp / zero app)"]
        META["Meta WhatsApp Cloud API (or Mock Adapter)"]
        LLM["LLM Provider (Mock / Optional Ollama / Cloud BYOK)"]
    end

    subgraph Core["services/backend — Modular Monolith (Spring Boot 4.2 + Modulith 2.2)"]
        direction LR
        subgraph E1["ENGINE 1: Business Engine"]
            ID["identity & tenant"]
            BIZ["business (profile, branches, catalogue)"]
            CRM["crm (customers, leads, consent)"]
            MSG["messaging (WhatsApp, inbox)"]
            BKG["booking (slots, atomic locks)"]
            CMP["campaign (Phase 2: broadcasts, ads, social)"]
            ANL["analytics (basic MVP, advanced P2)"]
        end

        subgraph E2["ENGINE 2: Automation Engine"]
            OUT["PG Outbox + Retry/DLQ Poller"]
            SCH["Scheduler & Rules"]
            OPT["Optional RabbitMQ Adapter"]
        end

        subgraph E3["ENGINE 3: Agentic AI Engine"]
            REG["AgentRegistry & Gateway"]
            ORC["AgentOrchestrator"]
            POL["PolicyEngine & ApprovalService"]
            TLS["MCP ToolRegistry & Executor"]
            MEM["MemoryService (pgvector)"]
        end
    end

    subgraph DefaultInfra["Default Lightweight Infra (MVP)"]
        PG[("PostgreSQL + pgvector (512m limit)")]
        FS["Local Filesystem (Dev) / S3 Port"]
        MEMC["In-Process Cache & Rate Limit"]
    end

    subgraph OptionalInfra["Optional Compose Profiles (Enable On Demand)"]
        RMQ["RabbitMQ (--profile broker)"]
        VK["Valkey (--profile cache)"]
        KC["Keycloak (--profile auth)"]
        S3["SeaweedFS/RustFS (--profile storage)"]
        OBS["Prometheus + Grafana (--profile observability)"]
    end

    WEB --> E1
    WEB --> E3
    CUST --> META --> MSG
    E1 --> OUT --> PG
    OUT -.-> OPT -.-> RMQ
    E3 --> TLS -->|"Authorized Service Ports Only"| E1
    E3 --> LLM
    E1 --> PG
    E1 --> MEMC
    E1 --> FS
    E3 --> PG
    Core -.-> OBS
    Core -.-> KC
    Core -.-> VK
    Core -.-> S3
```

## 2. Core Principles
1. **Modular Monolith, No Microservices / No Kubernetes for MVP:** Minimal RAM, single ACID transaction boundary, simple local dev.
2. **Optional Brokers & Caches:** PostgreSQL transactional outbox handles reliable async retries/DLQ out of the box; RabbitMQ, Valkey, Keycloak, S3, Prometheus/Grafana, and Ollama plug in cleanly via Spring abstractions and Compose profiles (`--profile`).
3. **Business Works Without AI (`NFR-007`):** Deterministic booking, inbox, CRM, consent, and analytics operate with zero LLM dependency.
4. **Authorized Tool Execution Only (`NFR-005`, `NFR-006`, `NFR-008`):** Agents never touch DB/shell/infra directly; `tenant_id` injected server-side; sensitive actions require human approval.
5. **Mock-First Offline Dev (`NFR-009`):** `MockWhatsAppAdapter`, `MockMetaAdsAdapter`, `MockSocialAdapter`, and `MockModelProvider` require zero paid API keys.

## 3. Target Stack & Licenses

| Layer | Technology | License | Default in `dev`? |
| :--- | :--- | :--- | :---: |
| Backend | Java 21 LTS (25-ready), Spring Boot 4.2.x, Spring Modulith 2.2.x, Spring AI 2.0.x, Maven | Apache-2.0 / GPLv2+CE | Yes (native) |
| Database | PostgreSQL 18/19 (or `pgvector/pgvector:pg17` slim) + Flyway | PostgreSQL / Apache-2.0 | **Yes (container, 512m)** |
| Frontend | React 19, TypeScript, Vite 8, Tailwind v4, shadcn/ui, TanStack Query 5 | MIT | Yes (native) |
| Cache / Rate Limit | Caffeine/Bucket4j -> optional **Valkey 9.x** | Apache-2.0 / BSD-3-Clause | Optional (`cache`) |
| Broker | PG outbox poller -> optional **RabbitMQ 4.x** | MPL-2.0 | Optional (`broker`) |
| IAM | Dev JWT stub *(blocked in `prod`)* -> optional **Keycloak 26.x** | Apache-2.0 | Optional (`auth`) |
| Storage | Local dir -> optional **RustFS/SeaweedFS** (`ADR-0004`, avoids EOL MinIO) | Apache-2.0 | Optional (`storage`) |
| Observability | Logs + Actuator -> optional **Prometheus + Grafana** *(internal ops only)* | Apache-2.0 / AGPLv3 | Optional (`observability`) |
| AI | `MockModelProvider` -> optional **Ollama** or cloud BYOK | Apache-2.0 / MIT | Optional (`ai`) |
| Testing / CI | JUnit, Mockito, Testcontainers, Playwright, GitHub Actions / Woodpecker CI | EPL / MIT / Apache-2.0 | CI / on-demand |

## 4. Related Docs
- [modules.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/modules.md) · [database.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/database.md) · [agentic-ai.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/agentic-ai.md) · [integrations.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/integrations.md) · [api-contracts.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/api-contracts.md) · [openapi.yaml](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/openapi.yaml)
