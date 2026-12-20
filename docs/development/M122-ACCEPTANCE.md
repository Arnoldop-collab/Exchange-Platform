# M122 验收记录 — Spot get-funding-asset withdrawing / btcValuation

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `POST /sapi/v1/asset/get-funding-asset` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| withdrawing | Funding 账户 `capital_withdraw_applies.status=7` 按币 SUM |
| needBtcValuation | true → 同源 dust 汇率；false → `btcValuation="0"` |
| 零余额 | free+locked=0 但 withdrawing>0 仍返回 |

## 已交付

- `AssetTransferService.getFundingAsset(..., needBtcValuation)`
- Controller 接受 query/body `needBtcValuation`
- `AssetTransferServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `AssetTransferServiceTest` | PASS |
| 冒烟：Funding pending + valuation | PASS（`M122_SMOKE_PASS=True`） |

## 范围外

- 合约模拟（继续延后至 M123+）
- **不**标记 production-ready
