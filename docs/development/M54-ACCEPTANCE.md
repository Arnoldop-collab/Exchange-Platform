# M54 验收记录 — OTOCO（One-Triggers-One-Cancels-the-Other）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/orderList/otoco` |
| 服务 | core `:18091` |

## 语义

| 腿 | 行为 |
|----|------|
| working | `LIMIT` / `LIMIT_MAKER`，立即入簿 |
| pendingAbove | 初始 `PENDING_NEW`；working 全成后激活为 LIMIT/LIMIT_MAKER |
| pendingBelow | 初始 `PENDING_NEW`；激活为 `STOP_LOSS_LIMIT` / `TAKE_PROFIT_LIMIT` |
| working 撤单/过期 | 取消两腿 pending |
| pending 任一终态 | 取消其余开放腿（含未成交 working） |
| 幂等 | `listClientOrderId` 按账户唯一 |

## 已交付

- `V20__otoco_order_lists.sql`：`contingency_type` 允许 `OTOCO`
- `OrderService.placeOtoco` / `handleOtocoTerminal`
- `POST /api/v1/orderList/otoco`（兼容 `/order/otoco`）
- 前端下单类型 `OTOCO`
- 单测 `OtocoPlaceValidationTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OtocoPlaceValidationTest` | PASS |
| 实机 place：working=`NEW` + 2×`PENDING_NEW`，`contingencyType=OTOCO` | PASS |
| 实机 cancel list → 三腿 `CANCELED`，`ALL_DONE` | PASS |
| 非法 workingType=`MARKET` → `UNSUPPORTED_TYPE` | PASS |
| 冒烟汇总 | PASS（`M54_SMOKE_PASS=True`） |

## 范围外

- OPO / trailing / pending MARKET+quoteOrderQty  
- 多实例事件总线  
- **不**标记 production-ready  
