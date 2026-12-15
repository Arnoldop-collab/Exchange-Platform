# M18 验收记录 — STOP_LOSS_LIMIT / TAKE_PROFIT_LIMIT

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot 条件限价单（LAST_PRICE 触发） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 类型 | 触发条件（LAST） |
|------|------------------|
| STOP_LOSS_LIMIT SELL | last ≤ stopPrice |
| STOP_LOSS_LIMIT BUY | last ≥ stopPrice |
| TAKE_PROFIT_LIMIT SELL | last ≥ stopPrice |
| TAKE_PROFIT_LIMIT BUY | last ≤ stopPrice |

触发前状态 `PENDING_TRIGGER`（不进撮合簿，已冻结）；触发后转 `NEW` 并 `placeLimit`。

## 已交付

- `V11__stop_orders.sql`：`stop_price` / `triggered`
- `StopTriggerRules` + `OrderService.activateStops`
- `LastPriceUpdatedEvent`（清算成交 / 行情投影 AFTER_COMMIT）
- 前端下单类型 + `stopPrice` 字段

## 已验证

| 用例 | 结果 |
|------|------|
| `StopTriggerRulesTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| `npm run build` | PASS |
| 实机下单 → `PENDING_TRIGGER` + stopPrice | PASS |
| 实机成交后条件单离开 open（已触发成交） | PASS |

## 范围外

- STOP_LOSS / TAKE_PROFIT 市价条件单、OCO、trailing  
- **不**标记 production-ready  
