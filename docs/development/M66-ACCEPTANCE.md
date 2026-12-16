# M66 验收记录 — Spot amend keep-priority

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `PUT /api/v3/order` 同价减量保持时间优先 |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 触发 | 同价且 `newOrigQty < currentOrigQty`（剩余 > 0） |
| 撮合 | `POST /api/v1/matching/amendReduce` — 原地缩量，**seq/队列位不变** |
| OMS | `AmendRules.keepPriority` → `MatchingClient.amendReduce`；失败则回退 cancel+place |
| 改价/加量 | 仍走 cancel + place（时间优先可能变化） |
| Journal | `AMEND_REDUCE` 可重放 |

## 已交付

- `BookOrder.reduceLeavesKeepPriority` + `SymbolMatcher.amendReduceKeepPriority`
- `MatchingEngine` / Controller / `JournalEntry.AMEND_REDUCE`
- OMS `AmendRules.keepPriority` + `OrderService.amend` 分支
- 单测 `KeepPriorityMatchingTest` / `AmendRulesTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `KeepPriorityMatchingTest` | PASS |
| `AmendRulesTest`（keepPriority） | PASS |
| 同价减量后先挂单仍先成交 | PASS |
| Journal 重放后 leaves/seq 一致 | PASS |
| 冒烟汇总 | PASS（`M66_SMOKE_PASS=True`） |

## 范围外

- iceberg / 条件单 / orderList 腿 keep-priority  
- 同价加量保持优先（Spot 亦不保持）  
- **不**标记 production-ready  
