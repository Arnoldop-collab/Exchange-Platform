# M107 验收记录 — Spot 充值历史 status / travelRuleStatus

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `GET /sapi/v1/capital/deposit/hisrec` `status` 0/1/2/6/7/8；`travelRuleStatus` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| travelRuleStatus | LOCAL 恒投影 `0`（无需 Travel Rule） |
| status 过滤 | 仅允许 `0/1/2/6/7/8`；否则 `INVALID_STATUS` |
| arrival 投影 | status `0/2/6/7/8` 可出现在 hisrec |
| ops seed | 允许 seed `0/2/6/7/8`；禁止 seed `1`（由 credit-apply 产生） |
| credit-apply | 仍仅 `7/8` 可上账 |

## 已交付

- Flyway `V55__capital_deposit_arrival_status_expand.sql`
- `CapitalHistoryService` status 分支 + `travelRuleStatus`
- `DepositCreditApplyService.seedArrival` 扩展

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalHistoryServiceTest` / `DepositCreditApplyServiceTest` | PASS |
| 冒烟：seed 0/2/6 → hisrec 过滤；成功充值 travelRuleStatus=0 | PASS（`M107_SMOKE_PASS=True`） |

## 范围外

- 真实 Travel Rule 申报链路  
- **不**标记 production-ready  
