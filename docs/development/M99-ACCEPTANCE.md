# M99 验收记录 — Spot 充值确认数

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `minConfirm`/`unLockConfirm`；`deposit/hisrec` `confirmTimes`/`unlockConfirm` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| minConfirm | `capital_network_limits.min_confirm`（如 BTC=`2`） |
| unLockConfirm | `capital_network_limits.unlock_confirm`（如 BTC=`3`） |
| getall networkList | 投影上述字段 |
| hisrec success | `confirmTimes=min/min`；`unlockConfirm=unLockConfirm` |
| hisrec pending/wrong | `confirmTimes=0/min` |

## 已交付

- Flyway `V50__capital_network_confirm.sql`
- `CapitalConfigService.minConfirm` / `unLockConfirm`
- `CapitalHistoryService` hisrec 投影接线

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / `CapitalHistoryServiceTest` | PASS |
| 冒烟：getall BTC minConfirm=2；hisrec confirmTimes=2/2 unlockConfirm=3 | PASS（`M99_SMOKE_PASS=True`） |

## 范围外

- 真实链上确认推进状态机  
- **不**标记 production-ready  
