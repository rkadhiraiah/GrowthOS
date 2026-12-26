# GrowthOS — Local Docker Compose

Hardware target: **i5-12500H · 16 GB RAM · 50 GB storage**.

## Quick Start (Default Lightweight Profile — PostgreSQL + `pgvector` Only)

```powershell
Copy-Item infrastructure/docker/.env.example infrastructure/docker/.env
docker compose -f infrastructure/docker/docker-compose.yml --env-file infrastructure/docker/.env up -d
```

- Uses **~512 MB** capped RAM and binds strictly to `127.0.0.1`.
- Logs rotate automatically (`max-size: 10m`, `max-file: 3`).

## Optional Profiles (Enable Only When Needed)

```powershell
# Enable Valkey cache/rate-limit
docker compose -f infrastructure/docker/docker-compose.yml --profile cache up -d

# Enable RabbitMQ broker
docker compose -f infrastructure/docker/docker-compose.yml --profile broker up -d

# Enable Keycloak dev IAM
docker compose -f infrastructure/docker/docker-compose.yml --profile auth up -d

# Enable Apache-2.0 SeaweedFS S3 storage (replaces EOL MinIO)
docker compose -f infrastructure/docker/docker-compose.yml --profile storage up -d

# Enable Prometheus + Grafana (internal ops only)
docker compose -f infrastructure/docker/docker-compose.yml --profile observability up -d

# Stop everything (preserves DB volume)
docker compose -f infrastructure/docker/docker-compose.yml down
```

> **Note:** Pin exact image digests/versions (e.g., `seaweedfs`, `prometheus`, `grafana`, `ollama`) prior to staging/production deployments. See [resource-allocation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/resource-allocation.md) for RAM/disk limits and cleanup commands.
