param(
    [Parameter(Mandatory = $true)][string]$BackupFile,
    [string]$RestoreContainer = "growthos-restore-verify-pg",
    [string]$DatabaseName = "growthos_restore_verify",
    [string]$DbUser = "growthos"
)

$ErrorActionPreference = "Stop"
$docker = "C:\Users\Kadhi\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe"
if (-not (Get-Command $docker -ErrorAction SilentlyContinue)) { $docker = "docker" }

# 1. Verify SHA-256 integrity manifest
$shaFile = "$BackupFile.sha256"
if (Test-Path $shaFile) {
    $expected = ((Get-Content $shaFile -Raw).Trim() -split '\s+')[0].ToLower()
    $actual = (Get-FileHash -Path $BackupFile -Algorithm SHA256).Hash.ToLower()
    if ($expected -ne $actual) { throw "SHA-256 mismatch! Expected=$expected Actual=$actual" }
    Write-Output "INTEGRITY_OK: sha256=$actual"
}

$sw = [System.Diagnostics.Stopwatch]::StartNew()
try {
    & $docker rm -f $RestoreContainer 2>$null | Out-Null
    & $docker run -d --rm --name $RestoreContainer `
        -e "POSTGRES_DB=$DatabaseName" `
        -e "POSTGRES_USER=$DbUser" `
        -e "POSTGRES_PASSWORD=restore_verify_only" `
        --memory=512m pgvector/pgvector:pg17 | Out-Null

    for ($i = 0; $i -lt 45; $i++) {
        & $docker exec $RestoreContainer pg_isready -h 127.0.0.1 -U $DbUser -d $DatabaseName 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) {
            & $docker exec $RestoreContainer psql -h 127.0.0.1 -U $DbUser -d $DatabaseName -tAc "SELECT 1;" 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                Start-Sleep -Seconds 1
                & $docker exec $RestoreContainer psql -h 127.0.0.1 -U $DbUser -d $DatabaseName -tAc "SELECT 1;" 2>$null | Out-Null
                if ($LASTEXITCODE -eq 0) { break }
            }
        }
        Start-Sleep -Seconds 1
    }
    if ($LASTEXITCODE -ne 0) { throw "Restore verification PostgreSQL container did not become ready over TCP" }

    & $docker cp $BackupFile "${RestoreContainer}:/tmp/restore.dump"
    if ($LASTEXITCODE -ne 0) { throw "Failed to copy backup dump into restore container" }
    & $docker exec $RestoreContainer pg_restore -h 127.0.0.1 -U $DbUser -d $DatabaseName --clean --if-exists --no-owner "/tmp/restore.dump"
    if ($LASTEXITCODE -ne 0) { throw "pg_restore exited with code $LASTEXITCODE" }

    $flywayCount = (& $docker exec $RestoreContainer psql -h 127.0.0.1 -U $DbUser -d $DatabaseName -tAc "SELECT COUNT(*) FROM flyway_schema_history WHERE success = TRUE;").Trim()
    if ($LASTEXITCODE -ne 0 -or -not ($flywayCount -match '^\d+$') -or [int]$flywayCount -lt 1) {
        throw "Invalid flyway_schema_history count after restore: '$flywayCount'"
    }
    $tenantCount = (& $docker exec $RestoreContainer psql -h 127.0.0.1 -U $DbUser -d $DatabaseName -tAc "SELECT COUNT(*) FROM tenants;").Trim()
    if ($LASTEXITCODE -ne 0 -or -not ($tenantCount -match '^\d+$')) {
        throw "Invalid tenants count after restore: '$tenantCount'"
    }
    $sw.Stop()
    Write-Output "RESTORE_VERIFY_OK: flyway_applied=$flywayCount tenants=$tenantCount elapsed_ms=$($sw.ElapsedMilliseconds)"
} finally {
    & $docker stop $RestoreContainer 2>$null | Out-Null
}
