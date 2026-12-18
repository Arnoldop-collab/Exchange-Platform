# M96 验收记录 — Spot Cloud-Mining 账本

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/asset/ledger-transfer/cloud-mining/queryByPage` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| type 248 | payment：扣减可用（`WITHDRAW_SIM`） |
| type 249 | refund：入账可用（`DEPOSIT_SIM`） |
| status | 仅持久化 `S`（SUCCESS） |
| queryByPage | `startTime`/`endTime` 必填；`endTime` 排他；分页 current/size |
| 幂等 | `clientTranId` 按账户唯一 |

## 已交付

- Flyway `V48__asset_cloud_mining_ledger.sql`
- `CloudMiningLedgerService` + AssetWalletController query/ops

## 已验证

| 用例 | 结果 |
|------|------|
| `CloudMiningLedgerServiceTest` / RateLimit | PASS |
| 冒烟：payment→query；refund→余额回补；幂等 | PASS（`M96_SMOKE_PASS=True`） |

## 范围外

- 真实云算力托管  
- **不**标记 production-ready  
