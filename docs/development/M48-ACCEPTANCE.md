# M48 验收记录 — DELETE /order 查询撤单

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `DELETE /api/v3/order` |
| 服务 | core `:18091`、matching `:18092` |

## 语义

| 参数 | 行为 |
|------|------|
| `symbol` | 必填；与委托不一致 → 404 |
| `orderId` / `origClientOrderId` | 至少其一（规则同 M47 query） |
| 成功 | 返回已撤委托；解冻资金；撮合撤簿 |
| 路径别名 | `DELETE /order/{id}` 仍可用 |

## 已交付

- `OrderService.cancelByQuery` / `DELETE /api/v1/order`
- 前端 `cancelOrderByQuery`
- 单测 `OrderCancelByQueryTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OrderCancelByQueryTest` / `OrderQueryTest` | PASS |
| 按 orderId / origClientOrderId 撤单 → CANCELED | PASS |
| 双 ID 不一致 → 400；openOrders 清空 | PASS |
| `npm run build` | PASS |
| 冒烟汇总 | PASS（`M48_SMOKE_PASS=True`） |

## 范围外

- `cancelRestrictions`、`newClientOrderId` 改单号撤单  
- **不**标记 production-ready  
