param(
    [Parameter(Mandatory = $true)][string]$PreviousImageTag,
    [string]$ComposeFile = "infrastructure/docker/docker-compose.staging.yml",
    [string]$EnvFile = "infrastructure/docker/.env.staging"
)

$ErrorActionPreference = "Stop"
Write-Output "Rolling back staging backend to $PreviousImageTag..."
$env:GROWTHOS_BACKEND_IMAGE = $PreviousImageTag
docker compose -f $ComposeFile --env-file $EnvFile up -d --no-deps backend
Write-Output "Rollback command dispatched. Verify /actuator/health/readiness returns UP."
Write-Output "Reminder: Application rollback does NOT revert Flyway migrations automatically; keep migrations backward-compatible."
