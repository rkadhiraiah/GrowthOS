# GrowthOS — Local Development Setup

**Document Status:** Sprint 2 Verified Baseline (Docker/PG runtime pending local Docker install)  
**Date:** 2026-12-27  
**Target Machine:** Intel Core i5-12500H · 16 GB RAM · 50 GB storage

## 1. Verified Local Toolchain

| Tool | Observed Status | Notes |
| :--- | :--- | :--- |
| **Git** | `2.51.0.windows.1` | Ready |
| **JDK** | `17.0.10 LTS`, `24.0.2`, **`25.0.4.1 LTS`** | **Java 21 LTS is not installed locally.** Set `JAVA_HOME=C:\Program Files\Java\jdk-25.0.4.1`; Maven compiles with `--release 21` bytecode target. |
| **Maven** | `3.9.16` | `C:\Softwares\apache-maven-3.9.16-bin\apache-maven-3.9.16\bin\mvn.cmd` |
| **Node.js / npm** | `v25.6.1` / `10.9.1` | Ready (`pnpm` not installed) |
| **Docker / Compose** | `29.10.2` / `v5.8.1` | Installed at `C:\Users\Kadhi\AppData\Local\Programs\DockerDesktop\resources\bin` (WSL2 backend; `growthos-postgres` running healthy ~49 MiB / 512 MiB cap) |
| **WSL** | `C:\WINDOWS\system32\wsl.exe` | Available for Docker Desktop WSL2 backend |

## 2. Running Without Docker (Sprint 2 Quick Verification)

```powershell
# Backend (uses 'nodb' profile excluding DataSource/JPA/Flyway; mock adapters active)
$env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.4.1"
mvn -f services/backend/pom.xml test
mvn -f services/backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=nodb -Dspring-boot.run.jvmArguments="-Xms128m -Xmx512m"

# Frontend
cd apps/web
npm install
npm run typecheck
npm test
npm run dev
```

## 3. Running With PostgreSQL (`dev` Profile — Once Docker Is Installed)

```powershell
Copy-Item infrastructure/docker/.env.example infrastructure/docker/.env
docker compose -f infrastructure/docker/docker-compose.yml --env-file infrastructure/docker/.env up -d

$env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.4.1"
mvn -f services/backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=dev -Dspring-boot.run.jvmArguments="-Xms128m -Xmx512m"
```

- Health endpoint: `http://localhost:8080/api/v1/health` · Actuator: `http://localhost:8080/actuator/health`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Frontend dashboard: `http://localhost:5173`
- Resource caps & cleanup: [resource-allocation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/resource-allocation.md)
- Optional Compose profiles: [infrastructure/docker/README.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/infrastructure/docker/README.md)
