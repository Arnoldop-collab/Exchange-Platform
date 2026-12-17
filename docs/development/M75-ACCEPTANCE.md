# M75 验收记录 — 定时对账 + tradeFee / assetDetail

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | ARCH-009 定时对账；Binance Spot `GET /sapi/v1/asset/tradeFee`、`GET /sapi/v1/asset/assetDetail` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 调度 | `ReconciliationScheduler` 周期跑只读对账；结果写入 `reconciliation_runs` |
| 缺口 | `balanced=false` → ERROR 日志 + `audit_logs` GAP |
| latest | `GET /ops|/admin/reconciliation/latest` |
| tradeFee | `makerCommission`/`takerCommission` = fee_bps/10000 |
| assetDetail | `depositStatus=true`；`withdrawStatus=false`（主网提现关闭） |

## 已交付

- Flyway `V33__reconciliation_runs.sql`
- `ReconciliationService.runAndPersist` / `latest`
- `ReconciliationScheduler`
- `AssetWalletService` + controller

## 已验证

| 用例 | 结果 |
|------|------|
| `ReconciliationServicePersistTest` / `AssetWalletServiceTest` | PASS |
| `POST /ops/reconciliation/run` → `balanced=true`；`GET /ops/reconciliation/latest` → `available=true,triggerSource=OPS` | PASS |
| `GET /asset/tradeFee?symbol=BTCUSDT` → maker/taker `0.001` | PASS |
| `GET /asset/assetDetail?asset=USDT` → `depositStatus=true`,`withdrawStatus=false` | PASS |

## 范围外

- 多实例调度锁 / Prometheus 告警  
- dust 兑换 → **M76**  

- **不**标记 production-ready  
