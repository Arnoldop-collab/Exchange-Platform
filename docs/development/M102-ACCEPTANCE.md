# M102 验收记录 — Spot 提现历史增强

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `GET /sapi/v1/capital/withdraw/history`（`withdrawOrderId` 时间窗；`transactionFee`） |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 默认窗 | 无 `withdrawOrderId` → ≤90 天 |
| withdrawOrderId | 缺省 start/end → 最近 7 天；显式区间必须 ≤7 天 |
| transactionFee | 非 Fast → `capital_network_limits.withdraw_fee`；Fast/Off-chain → `0` |
| confirmNo | 投影 `minConfirm` |

## 已交付

- `CapitalHistoryService.withdrawWindow` / fee+confirmNo 投影

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalHistoryServiceTest` | PASS |
| 冒烟：8 日+orderId 拒；simulate 提现后 fee=1 | PASS（`M102_SMOKE_PASS=True`） |

## 范围外

- 真实链上扣费结算  
- **不**标记 production-ready  
