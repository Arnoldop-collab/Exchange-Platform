# M89 验收记录 — Spot 充值历史增强

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/capital/deposit/hisrec`（`includeSource` / `txId` / `completeTime`） |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| includeSource=true | 返回 `sourceAddress`（LOCAL 合成 `LOCAL-SRC-{asset}-{hex}`） |
| txId | 按 ledger `idempotency_key` 精确过滤 |
| completeTime | 与 insertTime 同为入账完成 epoch ms |
| address | 关联 `capital_deposit_addresses`（若已 ensure） |

## 已交付

- `CapitalHistoryService.depositHistory` 参数扩展
- `CapitalController` 查询参数对接

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalHistoryServiceTest` | PASS |
| 冒烟：充值 → includeSource/`txId`/completeTime/地址投影 | PASS（`M89_SMOKE_PASS=True`） |

## 范围外

- 链上 source 地址真源  
- 主网充值确认流  
- **不**标记 production-ready  
