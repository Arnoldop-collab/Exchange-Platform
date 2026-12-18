# M95 验收记录 — Spot 内部提现门槛

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | `GET /sapi/v1/capital/config/getall` `withdrawInternalMin`；Fast Withdraw；Off-chain txId |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| capital_network_limits | 按资产配置 withdrawInternalMin / depositDust / withdrawMin/Max |
| getall | 投影上述字段到 LOCAL networkList |
| Fast Withdraw | amount &lt; withdrawInternalMin → `WITHDRAW_INTERNAL_MIN` |
| history | Fast 行 `txId=Off-chain transfer`，`transferType=1` |

## 已交付

- Flyway `V47__capital_network_limits.sql`
- `CapitalConfigService` 读表；`WithdrawApplyService` 闸门；history Off-chain 投影

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / `WithdrawApplyServiceTest` | PASS |
| 冒烟：getall USDT min=1；低于门槛拒；达标 Off-chain | PASS（`M95_SMOKE_PASS=True`） |

## 范围外

- 主网内部划转结算  
- **不**标记 production-ready  
