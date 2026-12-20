# M125 验收记录 — Spot convert-transfer

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `POST /sapi/v1/asset/convert-transfer`、`GET .../queryByPage` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| convert | `clientTranId` ≥20；幂等回放；LOCAL 仅 `USDT↔USDC` 1:1 |
| accountType | `MAIN`（默认 SPOT）/`CARD`（FUNDING） |
| status | 成功固定 `S`；type=`244` |
| queryByPage | start/end 必填；窗口 ≤90 天；分页 current/size |
| 账本 | `LedgerService.convertSpot`（SPOT/FUNDING） |

## 已交付

- Flyway `V61__asset_convert_transfer.sql`（USDC + `asset_convert_transfers`）
- `ConvertTransferService` + Controller + RateLimit 权重 5
- `ConvertTransferServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `ConvertTransferServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：USDT→USDC + 幂等回放 + queryByPage | PASS（`M125_SMOKE_PASS=True`） |

## 范围外

- BUSD 及其他稳定币对  
- 非 1:1 汇率做市  
- 合约模拟（继续延后至 M127+）  
- **不**标记 production-ready  
