$ErrorActionPreference = "Stop"
Set-Location "$PSScriptRoot\.."

if (-not (Test-Path .env)) {
  Copy-Item .env.example .env
  Write-Host "Created .env from .env.example"
}

docker compose -f deployment/docker-compose/docker-compose.yml --env-file .env up -d
Write-Host "Infrastructure starting. Run .\scripts\infra-health.ps1 to verify."
