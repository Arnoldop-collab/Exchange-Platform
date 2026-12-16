# M37 验收记录 — allOrders / myTrades 过滤

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/allOrders`、`GET /api/v3/myTrades` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 接口 | 参数 | 行为 |
|------|------|------|
| `GET /allOrders` | symbol? orderId? startTime? endTime? limit | SQL 过滤；`orderId` → id≥orderId 升序；否则最新在前 |
| `GET /myTrades` | symbol? orderId? startTime? endTime? fromId? limit | 既有能力文档化 + 前端封装 |

- 双边时间窗跨度 > 24h → `INVALID_TIME`
- endTime < startTime → `INVALID_TIME`

## 已交付

- `OrderService.listHistory` 动态过滤 + 24h 守卫单测
- 前端 `allOrders` / 增强 `myTrades`

## 已验证

| 用例 | 结果 |
|------|------|
| `AllOrdersQueryGuardTest` | PASS |
| 实机 allOrders orderId / 非法时间窗 | PASS（`ALL_ORDERS_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- 跨账户运营查询、游标 token  
- **不**标记 production-ready  
