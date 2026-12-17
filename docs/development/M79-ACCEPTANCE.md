# M79 验收记录 — Spot assetDividend 资产分红

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/asset/assetDividend` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 查询 | 窗口 ≤ 180 天；`limit` 默认 20、最大 500 |
| direction | `1` 入账；`-1` 扣回 |
| 账本 | 入账 Dr HOT / Cr USER；扣回反向；幂等 |
| ops | `POST /ops/asset/dividend` LOCAL 模拟发放（非主网空投托管） |

## 已交付

- Flyway `V36__asset_dividends.sql`
- `LedgerService.applyDividend`
- `AssetDividendService` + controller

## 已验证

| 用例 | 结果 |
|------|------|
| `AssetDividendServiceTest` | PASS |
| `POST /ops/asset/dividend` 入账幂等 `reused=true`；扣回 direction=-1 | PASS |
| `GET /asset/assetDividend` total=2；>180 天窗口拒绝 | PASS |

## 范围外

- 链上空投 / 主网托管分红  
- 合约模拟  
- **不**标记 production-ready  
