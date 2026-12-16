# M67 验收记录 — Spot order amend keepPriority 专用接口

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `PUT /api/v3/order/amend/keepPriority` + `GET /api/v3/order/amendments` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 减量 | 必填 `newQty`；同价；严格小于当前 `origQty`；剩余 > 0 |
| 优先 | 撮合 `amendReduce` 保持 seq/队列位 |
| clientId | 可选 `newClientOrderId`；缺省随机生成；可传当前 id 复用 |
| 审计 | `order_amendments`（Flyway V27）；`executionId` = 行 id |
| 查询 | `GET /api/v1/order/amendments?symbol=&orderId=` |

## 已交付

- `PUT /api/v1/order/amend/keepPriority`（`amendedOrder` + `executionId`）
- `GET /api/v1/order/amendments`
- `AmendRules.planKeepPriority` + OMS 记录审计
- 通用 `PUT /order` 同价减量路径同步写 amendments

## 已验证

| 用例 | 结果 |
|------|------|
| `AmendRulesTest`（planKeepPriority） | PASS |
| 专用 keepPriority 减量 + 簿深度下降 | PASS |
| `GET /order/amendments` 返回 executionId/qty | PASS |
| 冒烟汇总 | PASS（`M67_SMOKE_PASS=True`） |

## 范围外

- iceberg / orderList 腿 keep-priority  
- STP `DECREMENT`  
- **不**标记 production-ready  
