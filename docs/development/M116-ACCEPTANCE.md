# M116 验收记录 — Spot networkList.name + isLegalMoney

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/capital/config/getall` → `networkList.name`、`isLegalMoney` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| network name | `capital_network_limits.network_name` → networkList.`name` |
| 种子 | 默认 `Local Simulated Network`；USDT → `Local Simulated Network (USDT)` |
| isLegalMoney | `assets.is_legal_money` → 币种行；默认 false |
| ops | `POST /ops/capital/network/name`；`POST /ops/capital/asset/legal-money` |

## 已交付

- Flyway `V60__capital_network_name_legal.sql`
- `CapitalConfigService` 投影 + ops
- CapitalController 端点

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` | PASS |
| 冒烟：USDT 网络名；legal-money 切换后 getall | PASS（`M116_SMOKE_PASS=True`） |

## 范围外

- 多网络真实链名称目录  
- **不**标记 production-ready  
