# M57 验收记录 — orderList/oco above/below 参数

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/orderList/oco`（above*/below* 字段） |
| 服务 | core `:18091` |

## 语义

| 风格 | 字段 |
|------|------|
| 新版（优先） | `aboveType`/`abovePrice`/`aboveTimeInForce`/`aboveClientOrderId` + `belowType`/`belowPrice`/`belowStopPrice`/`belowClientOrderId` |
| 旧版（兼容） | `price` + `stopPrice`/`stopLimitPrice`/`stopLimitType` |

LOCAL：`aboveType` ∈ LIMIT / LIMIT_MAKER；`belowType` ∈ STOP_LOSS_LIMIT / TAKE_PROFIT_LIMIT。

## 已交付

- `PlaceOcoRequest` above/below 字段 + Controller 归一化
- `OrderService.placeOco` 支持 LIMIT_MAKER 上腿
- 单测：非法 `aboveType=MARKET`

## 已验证

| 用例 | 结果 |
|------|------|
| `OcoPlaceValidationTest` | PASS |
| 实机 above=`LIMIT_MAKER` + below=`STOP_LOSS_LIMIT` | PASS |
| 非法 above=`MARKET` → `UNSUPPORTED_TYPE` | PASS |
| 冒烟汇总 | PASS（`M57_SMOKE_PASS=True`） |

## 范围外

- above/below 市价腿、quoteOrderQty  
- OPO  
- **不**标记 production-ready  
