# M46 验收记录 — POST /order/test

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/order/test` |
| 服务 | core `:18091`（USER_DATA） |

## 语义

| 行为 | 说明 |
|------|------|
| 请求体 | 与 `POST /order` 相同 |
| 校验 | 复用 `prepareValidatedOrder`（过滤器、挂单上限、市价参考等） |
| 成功 | `data: {}`；**不**冻结资金、**不**写 orders、**不**进撮合 |
| 失败 | 与真实下单相同业务错误码（如 `PRICE_FILTER`） |

## 已交付

- `OrderService.testPlace` / `POST /api/v1/order/test`
- 前端 `exchangeApi.testOrder`
- 单测 `OrderTestPlaceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OrderTestPlaceTest` | PASS |
| `OrderServiceFilterGuardTest` / `LimitMakerTifGuardTest` 回归 | PASS |
| 实机 test `data:{}`；坏 tick → `PRICE_FILTER`；openOrders 不变 | PASS（`M46_SMOKE_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- `computeCommissionRates` 扩展字段、签名时间戳专用测试头  
- **不**标记 production-ready  
