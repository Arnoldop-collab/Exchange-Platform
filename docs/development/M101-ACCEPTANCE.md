# M101 验收记录 — Spot 提现费 / 到账时长

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `withdrawFee` / `estimatedArrivalTime`；`asset/assetDetail` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| withdrawFee | `capital_network_limits.withdraw_fee`（如 USDT=`1`，BTC=`0.0005`） |
| estimatedArrivalTime | 分钟整数（如 BTC=`30`） |
| getall networkList | 投影上述字段 |
| assetDetail | `minWithdrawAmount` / `withdrawFee` 同源；主网提现仍关闭 |

## 已交付

- Flyway `V51__capital_network_withdraw_fee.sql`
- `CapitalConfigService.withdrawFee` / `estimatedArrivalTime` / `withdrawMin`
- `AssetWalletService.assetDetail` 接线

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / `AssetWalletServiceTest` | PASS |
| 冒烟：getall BTC fee/arrival；assetDetail 对齐 | PASS（`M101_SMOKE_PASS=True`） |

## 范围外

- 真实链上扣费与到账推进  
- **不**标记 production-ready  
