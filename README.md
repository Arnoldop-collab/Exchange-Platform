# Exchange Platform

Binance-inspired digital asset exchange **research & simulation** platform.

> Not affiliated with Binance. No proprietary source code or brand assets. Phase M0 = architecture foundation only.

## Stack

| Layer | Choice |
|-------|--------|
| Frontend | React + TypeScript + Vite + Ant Design |
| Backend | Java 21 + Spring Boot 3.3 (modular monolith) |
| Matching | Independent Java process |
| Data | PostgreSQL, Redis, Kafka, ClickHouse |
| Deploy | Docker Compose → Kubernetes later |

## Modes

1. **LOCAL** — local matcher + ledger + simulated funds  
2. **TESTNET** — Binance Spot Testnet adapter (isolated)  
3. **MARKET_DATA** — public market data research  

## Quick start (M0)

```powershell
cd D:\Exchange-Platform
Copy-Item .env.example .env   # if needed
.\scripts\infra-up.ps1
.\scripts\infra-health.ps1

mvn -f backend\pom.xml -DskipTests package
mvn -f matching-engine\pom.xml -DskipTests package
mvn -f integrations\binance-adapter\pom.xml -DskipTests package

cd frontend\exchange-web; npm install; npm run dev
cd ..\exchange-admin; npm install; npm run dev
```

### Ports

| Service | Port |
|---------|------|
| exchange-web | 5173 |
| exchange-admin | 5174 |
| gateway | 18090 |
| core | 18091 |
| matching | 18092 |
| binance-adapter | 18093 |
| PostgreSQL | 5432 |
| Redis | 16379（避开本机已占用的 6379） |
| Kafka | 9092 |
| ClickHouse | 8123 |
| Prometheus | 9090 |
| Grafana | 3000 |

## Documentation

Start at [`docs/product/PRD-001-platform-overview.md`](docs/product/PRD-001-platform-overview.md) and [`docs/development/DEVELOPMENT-PLAN.md`](docs/development/DEVELOPMENT-PLAN.md).

## Safety

- Simulated funds only in early phases  
- No real API keys in git  
- Real withdraw / mainnet signing disabled by default  
