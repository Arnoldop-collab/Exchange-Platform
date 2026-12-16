# M53 验收记录 — OTO（One-Triggers-the-Other）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/orderList/oto` |
| 服务 | core `:18091` |

## 语义

| 腿 | 行为 |
|----|------|
| working | `LIMIT` / `LIMIT_MAKER`，立即入簿 |
| pending | 初始 `PENDING_NEW`（不上簿）；working **完全成交**后激活 |
| working 撤单/过期 | 取消 pending |
| pending 终态 | 取消仍开放的 working |
| 幂等 | `listClientOrderId` 按账户唯一 |

LOCAL pending 类型：`LIMIT` / `LIMIT_MAKER` / `STOP_LOSS_LIMIT` / `TAKE_PROFIT_LIMIT`。

## 已交付

- `V19__oto_order_lists.sql`：`contingency_type` 允许 `OTO`
- `OrderStatus.PENDING_NEW` + 开放单 SQL 含该状态
- `OrderService.placeOto` / `handleOtoTerminal` / `activatePendingOto`
- `POST /api/v1/orderList/oto`（兼容 `/order/oto`）
- 前端下单类型 `OTO`
- 单测 `OtoPlaceValidationTest`、`OrderStatusOtoTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OtoPlaceValidationTest` | PASS |
| `OrderStatusOtoTest` | PASS |
| `OcoPlaceValidationTest` 回归 | PASS |
| 实机 place：working=`NEW` + pending=`PENDING_NEW`，`contingencyType=OTO` | PASS |
| 实机 cancel list → 两腿 `CANCELED`，`listStatus=ALL_DONE` | PASS |
| 非法 workingType=`MARKET` → `UNSUPPORTED_TYPE` | PASS |
| 冒烟汇总 | PASS（`M53_SMOKE_PASS=True`） |

## 范围外

- OTOCO / OPO / trailing  
- pending `MARKET` + `quoteOrderQty`  
- Redis/多实例事件总线  
- **不**标记 production-ready  
