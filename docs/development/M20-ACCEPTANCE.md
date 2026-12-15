# M20 验收记录 — cancelReplace（撤旧挂新）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/order/cancelReplace` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

- `POST /api/v1/order/cancelReplace`：先撤指定挂单，再按下单参数挂新单
- `cancelReplaceMode=STOP_ON_FAILURE`（默认）：撤单失败则不尝试新单（`CANCEL_REJECTED`）
- `ALLOW_FAILURE`：撤单失败仍尝试新单
- OCO 腿拒绝改单（`OCO_CANCEL_REPLACE_UNSUPPORTED`）；请用 `orderList` 撤销
- 新单 `clientOrderId` 必填；可用 `cancelOrderId` 或 `cancelClientOrderId`

## 已交付

- `CancelReplaceView` + `OrderService.cancelReplace`
- REST `/order/cancelReplace`
- 前端 openOrders「Replace」（非 OCO 限价/条件单，价格微调重挂）
- 单测：`CancelReplaceValidationTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `CancelReplaceValidationTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| `npm run build` | PASS |
| 实机 cancelReplace STOP_ON_FAILURE（旧撤新挂、openOrders 切换） | PASS |

## 范围外

- 字段级 PATCH（仅改价/仅改量）  
- 冰山 / GTX  
- **不**标记 production-ready  
