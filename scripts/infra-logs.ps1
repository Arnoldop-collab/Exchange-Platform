param(
  [string]$Service = ""
)
Set-Location "$PSScriptRoot\.."
if ($Service) {
  docker compose -f deployment/docker-compose/docker-compose.yml --env-file .env logs -f $Service
} else {
  docker compose -f deployment/docker-compose/docker-compose.yml --env-file .env logs -f --tail=100
}
