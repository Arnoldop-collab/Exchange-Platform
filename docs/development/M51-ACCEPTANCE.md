# M51 验收记录 — newOrderRespType

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `newOrderRespType` = ACK / RESULT / FULL |
| 服务 | core `:18091` |

## 语义

| 值 | 行为 |
|----|------|
| 默认 | `LIMIT`/`MARKET` → FULL；其它类型 → ACK |
| ACK | symbol / orderId / orderListId / clientOrderId / transactTime |
| RESULT | ACK + 价格数量状态侧等 |
| FULL | RESULT + `fills[]`（本单成交） |

## 已交付

- `NewOrderRespTypes` + `POST /order` 投影
- 前端 `newOrderRespType` 可选字段
- 单测 `NewOrderRespTypesTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `NewOrderRespTypesTest` | PASS |
| ACK 无 origQty；RESULT 有 qty 无 fills；FULL 有 fills[] | PASS |
| 非法 FAST → 400 | PASS |
| `npm run build` | PASS |
| 前端 http://127.0.0.1:5173/ | PASS（已重启 Vite） |
| 冒烟汇总 | PASS（`M51_SMOKE_PASS=True`） |

## 范围外

- `workingFloor`、margin 字段、fills 超大分页  
- **不**标记 production-ready  
