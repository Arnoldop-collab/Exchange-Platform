# M119 验收记录 — Spot wallet/balance withdrawing

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/asset/wallet/balance` → `assetBalances[].withdrawing` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| withdrawing | 该钱包账户 `capital_withdraw_applies.status=7` 按币 SUM（非跨钱包汇总） |
| needBalanceDetail | 未请求明细时不查 withdrawing、不返回 assetBalances |
| 零余额 | free+locked=0 但 withdrawing>0 仍出现在 assetBalances |
| 权威 | 账本 available 仍为准；withdrawing 为 pending 出金投影 |

## 已交付

- `CapitalConfigService.pendingWithdrawingByAccount`
- `WalletBalanceService` 明细投影
- `WalletBalanceServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `WalletBalanceServiceTest` | PASS |
| 冒烟：pending apply → Spot assetBalances.withdrawing | PASS（`M119_SMOKE_PASS=True`） |

## 范围外

- 合约模拟（继续延后至 M120+）
- **不**标记 production-ready
