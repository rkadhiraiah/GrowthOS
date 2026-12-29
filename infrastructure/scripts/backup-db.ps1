param(
    [Parameter(Mandatory = $true)][string]$ContainerName,
    [Parameter(Mandatory = $true)][string]$DatabaseName,
    [string]$DbUser = "growthos",
    [string]$OutputDir = "backups"
)

$ErrorActionPreference = "Stop"
$docker = "C:\Users\Kadhi\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe"
if (-not (Get-Command $docker -ErrorAction SilentlyContinue)) { $docker = "docker" }

New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null
$timestamp = (Get-Date).ToUniversalTime().ToString("yyyyMMddTHHmmssZ")
$dumpPath = Join-Path $OutputDir "$DatabaseName-$timestamp.dump"

Write-Output "Creating PostgreSQL custom-format backup from $ContainerName/$DatabaseName..."
& $docker exec $ContainerName pg_dump -U $DbUser -d $DatabaseName -Fc -f "/tmp/growthos.dump"
if ($LASTEXITCODE -ne 0) { throw "pg_dump exited with code $LASTEXITCODE" }
& $docker cp "${ContainerName}:/tmp/growthos.dump" $dumpPath
if ($LASTEXITCODE -ne 0) { throw "docker cp failed with code $LASTEXITCODE" }
& $docker exec $ContainerName rm -f "/tmp/growthos.dump" | Out-Null

$hash = (Get-FileHash -Path $dumpPath -Algorithm SHA256).Hash.ToLower()
"$hash  $(Split-Path $dumpPath -Leaf)" | Out-File -FilePath "$dumpPath.sha256" -Encoding ascii

# Retain only last 7 daily backups
Get-ChildItem -Path $OutputDir -Filter "$DatabaseName-*.dump" | Sort-Object CreationTime -Descending | Select-Object -Skip 7 | ForEach-Object {
    Remove-Item -Force $_.FullName -ErrorAction SilentlyContinue
    Remove-Item -Force "$($_.FullName).sha256" -ErrorAction SilentlyContinue
}

Write-Output "BACKUP_OK: $dumpPath (sha256=$hash)"
