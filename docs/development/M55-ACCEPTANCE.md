# M55 验收记录 — openOrderList / allOrderList / 查询撤单

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/openOrderList`、`GET /api/v3/allOrderList`、`GET|DELETE /api/v3/orderList` |
| 服务 | core `:18091` |

## 语义

| 接口 | 行为 |
|------|------|
| `GET /openOrderList` | `list_status=EXECUTING` 的订单列表 |
| `GET /allOrderList` | 全量列表；`fromId` 与时间互斥；双时间窗 ≤24h；limit 默认 500/最大 1000 |
| `GET /orderList` | `orderListId` 和/或 `origClientOrderId`（listClientOrderId） |
| `DELETE /orderList` | 按 `orderListId` 和/或 `listClientOrderId` 撤列表 |
| 路径版 | 保留 `GET|DELETE /orderList/{id}` |

## 已交付

- `OrderService.queryOrderList` / `openOrderLists` / `allOrderLists` / `cancelOrderListByQuery`
- Controller 查询参数路由 + 权重（4 / 6 / 20）
- 前端 API：`queryOrderList` / `openOrderLists` / `allOrderLists` / `cancelOrderListByQuery`
- 单测 `OrderListQueryGuardTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OrderListQueryGuardTest` | PASS |
| place OTO → openOrderList / allOrderList 可见 | PASS |
| `GET /orderList?origClientOrderId=` | PASS |
| `DELETE /orderList?listClientOrderId=` → `ALL_DONE` | PASS |
| 缺参 `GET /orderList` → `ORDER_LIST_ID_REQUIRED` | PASS |
| 冒烟汇总 | PASS（`M55_SMOKE_PASS=True`） |

## 范围外

- Binance `listStatusType` / `listOrderStatus` 细粒度枚举投影  
- 合约模拟（延后）  
- **不**标记 production-ready  
