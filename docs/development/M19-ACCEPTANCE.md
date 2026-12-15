# M19 验收记录 — OCO（One-Cancels-the-Other）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot OCO（LIMIT + stop-limit；一腿终态取消另一腿） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

- `POST /api/v1/order/oco`：原子创建 `order_lists` + LIMIT 腿 + `STOP_LOSS_LIMIT`/`TAKE_PROFIT_LIMIT` 腿
- 任一腿 `FILLED` / `CANCELED` / `EXPIRED` → `OrderTerminalEvent`（AFTER_COMMIT）取消对腿，列表 → `ALL_DONE`
- `DELETE /api/v1/orderList/{id}`：撤销列表内所有未完成腿
- 幂等：`listClientOrderId` 按账户唯一

## 已交付

- `V12__oco_order_lists.sql`：`order_lists` + `orders.order_list_id`
- `OrderService.placeOco` / `cancelOrderList` / `onOrderTerminal`
- `OcoSiblingCancelListener`
- 前端下单类型 `OCO`（limit / stop / stopLimitPrice）
- 单测：`OcoPlaceValidationTest`、`OrderServiceFilterGuardTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OcoPlaceValidationTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| `StopTriggerRulesTest` | PASS |
| `npm run build` | PASS |
| 实机 `POST /order/oco` → 2 腿（LIMIT NEW + STOP PENDING_TRIGGER） | PASS |
| 撤销 LIMIT 腿 → 对腿 CANCELED、list=`ALL_DONE` | PASS |

## 范围外

- OTO / OTOCO、trailing、市价条件腿  
- 多实例共享事件总线  
- **不**标记 production-ready  
