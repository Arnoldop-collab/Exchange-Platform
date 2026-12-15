# M21 验收记录 — 撤销全部挂单（cancel openOrders）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `DELETE /api/v3/openOrders` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

- `DELETE /api/v1/openOrders?symbol=`：撤销账户下所有未完成订单（可按交易对过滤）
- 含 `PENDING_TRIGGER` 条件单；OCO 腿一并撤销后刷新 `order_lists` → `ALL_DONE`
- 返回被撤销订单列表（可为空）

## 已交付

- `OrderService.cancelOpenOrders`
- REST `DELETE /openOrders`（与 GET 同路径异方法）
- 前端 openOrders「Cancel all」

## 已验证

| 用例 | 结果 |
|------|------|
| `npm run build` | PASS |
| 实机多挂单后 DELETE openOrders → open=0 | PASS |

## 范围外

- 按 side 过滤批量撤  
- **不**标记 production-ready  
