# Exchange-Platform — Production-Grade Digital Asset Exchange

独立数字资产交易平台工程，对标 **Binance Spot 公开可验证** 的产品行为、API 风格与行业工程/账务/安全实践。

> **Not affiliated with Binance.**  
> 不声称复刻币安内部架构、未公开风控或同等生产性能。  
> 真实资金托管与主网签名 **默认关闭**；未通过生产准入与独立安全评审前不得接入真实资金。

## 当前阶段

- 功能垂直切片：M0–M5（本地撮合 → 账本 → OMS → 成交清算 → myTrades）已具备演示与验收记录  
- **生产级状态：未达标** — 见 [`PROJECT-STATUS.md`](PROJECT-STATUS.md)  
- 架构蓝图（请先评审）：[`docs/architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md`](docs/architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md)

## 质量维度

| 维度 | 要求 |
|------|------|
| 交易正确性 | 不超卖、不重复成交 |
| 资金安全 | 复式记账、可对账、可追溯 |
| 高并发 | 分区撮合；压测说话 |
| 高可用 | 故障演练与 RPO/RTO |
| 安全 | ASVS 基线；托管独立域 |
| 工程质量 | 门禁、观测、可回滚 |

## Stack

| Layer | Choice |
|-------|--------|
| Frontend | React + TypeScript + Vite + Ant Design |
| Backend | Java 21 + Spring Boot 3.3（模块化单体） |
| Matching | 独立进程（目标：journal + 单写者分区） |
| Data | PostgreSQL（账本权威）、Redis（非资金权威）、Kafka、ClickHouse |
| Deploy | Docker Compose → Kubernetes |

## Modes

1. **LOCAL** — 本地撮合 + 账本 + 模拟资金  
2. **TESTNET** — Binance Spot Testnet 适配（隔离）  
3. **MARKET_DATA** — 公开行情研究  

禁止跨模式混合订单/余额/成交。

## Quick start

```powershell
cd D:\Exchange-Platform
Copy-Item .env.example .env   # if needed
.\scripts\infra-up.ps1
.\scripts\infra-health.ps1

mvn -f backend\pom.xml -DskipTests package
mvn -f matching-engine\pom.xml -DskipTests package

# core :18091  matching :18092  gateway :18090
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
| Redis | 16379 |
| Kafka | 9092 |
| ClickHouse | 8123 |
| Prometheus | 9090 |
| Grafana | 3000 |

## Documentation

1. [Production Architecture Blueprint](docs/architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md)（五问评审）  
2. [docs/README.md](docs/README.md)  
3. [DEVELOPMENT-PLAN](docs/development/DEVELOPMENT-PLAN.md)  
4. ARCH-009～020 生产级专题  

## Safety

- 早期仅模拟资金  
- 禁止密钥进 git  
- 真实提现 / 主网签名默认关闭  
