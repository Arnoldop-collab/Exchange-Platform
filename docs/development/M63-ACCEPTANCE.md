# M63 验收记录 — Spot GTD (goodTillDate)

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `timeInForce=GTD` + `goodTillDate` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| `timeInForce=GTD` | LIMIT only（LOCAL） |
| `goodTillDate` | epoch ms；须 ≥ now + 60s |
| 到期 | 扫单撤簿 → `EXPIRED` + 释放冻结 |
| 扫单 | `GtdExpiryScheduler`（默认 1s） |

## 已交付

- Flyway `V25__gtd_orders.sql`
- `GtdRules` + place/testPlace 接线 + `OrderView`/`newOrderRespType` 投影
- `OrderService.expireDueGtdOrders` + scheduler

## 已验证

| 用例 | 结果 |
|------|------|
| `GtdRulesTest` + OrderView 相关单测 | PASS |
| 缺 `goodTillDate` / 过近到期 → `PARAM_EXCEPTION` | PASS |
| place RESULT：`timeInForce=GTD` + `goodTillDate` | PASS |
| 到期扫单 → `EXPIRED`（撤簿+解冻） | PASS |
| 冒烟汇总 | PASS（`M63_SMOKE_PASS=True`） |

## 范围外

- GTD + iceberg / 条件单 / OCO 腿  
- matching 内嵌时钟过期（OMS 扫单）  
- **不**标记 production-ready  
