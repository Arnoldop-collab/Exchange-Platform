# M111 验收记录 — Spot 提现驳回（Pending Top-Up → Rejected）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance withdraw status `3 Rejected`；Pending Top-Up 可被拒 |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| ops reject | `POST /ops/capital/withdraw/reject`：status `7→3` |
| 资金 | 复式冲正入账（幂等键 `wdreject:{orderId}`），与 cancel 同安全路径 |
| history | `status=3`；`info=REJECTED`；`completeTime` 非空 |
| 幂等 | 已 Rejected 再拒 → `reused=true` |

## 已交付

- Flyway `V56__capital_withdraw_reject_status.sql`
- `WithdrawApplyService.reject` + CapitalController ops
- history `info` 投影

## 已验证

| 用例 | 结果 |
|------|------|
| `WithdrawCancelServiceTest` reject 用例 | PASS |
| 冒烟：pending→reject→status3 + 余额回补 | PASS（`M111_SMOKE_PASS=True`） |

## 范围外

- 主网审核工作流 / Travel Rule  
- **不**标记 production-ready  
