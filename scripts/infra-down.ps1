$ErrorActionPreference = "Stop"
Set-Location "$PSScriptRoot\.."
docker compose -f deployment/docker-compose/docker-compose.yml --env-file .env down
