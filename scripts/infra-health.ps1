$ErrorActionPreference = "Continue"
Set-Location "$PSScriptRoot\.."
docker compose -f deployment/docker-compose/docker-compose.yml --env-file .env ps
Write-Host "----"
docker inspect --format='{{.Name}} {{.State.Health.Status}}' exchange-postgres exchange-redis exchange-kafka exchange-clickhouse exchange-prometheus exchange-grafana 2>$null
