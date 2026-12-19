# M104 验收记录 — Spot 提现步长 / denomination

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `withdrawIntegerMultiple` / `denomination`；提现 min/max |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| withdrawIntegerMultiple | 来自 `capital_network_limits`（如 USDT=`0.01`）；`0` 关闭步长闸门 |
| denomination | 展示用整数（默认 `1`） |
| assertWithdrawAmount | busy/enable → min → max → 步长；拒码 `BELOW_WITHDRAW_MIN` / `ABOVE_WITHDRAW_MAX` / `WITHDRAW_STEP` |
| 接线 | simulate withdraw / apply |

## 已交付

- Flyway `V53__capital_network_withdraw_step.sql`
- `CapitalConfigService.assertWithdrawAmount`
- getall 投影 `withdrawIntegerMultiple` / `denomination`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` | PASS |
| 冒烟：非步长拒；低于 min 拒；满足 min+step 可提 | PASS（`M104_SMOKE_PASS=True`） |

## 范围外

- 主网签名扣费  
- **不**标记 production-ready  
