# M91 验收记录 — Spot VIP 提现额度 + pending 完成

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | 公开 VIP 提现限额相对倍率；LOCAL `withdraw/quota`；pending complete |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| VIP 倍率 | 0–3→1x；4→2x；5→3x；6→5x；7→8x；8→10x；9→12x（相对 Regular） |
| wdQuota | `baseWdQuota × VIP倍率` |
| usedWdQuota | 仅计 status 6/7（取消 status=1 不计） |
| complete | status 7→6；无账本变动 |

## 已交付

- `WithdrawQuotaService` VIP 倍率
- `WithdrawApplyService.complete` + `POST /ops/capital/withdraw/complete`

## 已验证

| 用例 | 结果 |
|------|------|
| `WithdrawQuotaServiceTest` / `WithdrawCancelServiceTest` | PASS |
| 冒烟：VIP5 → wdQuota=30000；pending→complete→status6 | PASS（`M91_SMOKE_PASS=True`） |

## 范围外

- 声称币安实时限额绝对值  
- 主网热钱包顶仓  
- **不**标记 production-ready  
