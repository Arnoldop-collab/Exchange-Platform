# M59 验收记录 — Spot OPO（One-Pays-the-Other）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/orderList/opo` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| working | `BUY` + `LIMIT`/`LIMIT_MAKER`，立即入簿；仅冻结 working 资金 |
| pending | `SELL`，初始 `PENDING_NEW`，`origQty=0`，无 reservation |
| working 完全成交 | 用 `executedQty` 按 `LOT_SIZE` 下取整 sizing → 冻结 base → 激活 pending |
| working 撤单/过期 | 取消 pending（无冻结可释） |
| 方向约束 | 仅 working=`BUY` + pending=`SELL` |

LOCAL pending 类型：`LIMIT` / `LIMIT_MAKER` / `STOP_LOSS_LIMIT` / `TAKE_PROFIT_LIMIT`。  
`exchangeInfo.opoAllowed=true`（且需 `otoAllowed`）。

## 已交付

- `V22__opo_order_lists.sql`：`contingency_type` 允许 `OPO`
- `OrderService.placeOpo` / `placeUnsizedOpoPending` / `sizeOpoPendingFromWorking`
- `POST /api/v1/orderList/opo`
- 单测 `OpoPlaceValidationTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OpoPlaceValidationTest`（2） | PASS |
| `ExchangeInfoCapabilitiesTest` / `OtoPlaceValidationTest` 回归 | PASS |
| exchangeInfo `opoAllowed=true` | PASS |
| 非法 workingSide=`SELL` → `INVALID_SIDE` | PASS |
| 实机 place：pending `origQty=0` + `PENDING_NEW`，仅需 USDT | PASS |
| 实机 working 成交后 pending sizing=`0.01` 且 `NEW` | PASS |
| 冒烟汇总 | PASS（`M59_SMOKE_PASS=True`） |

## 范围外

- OPOCO  
- 成交过程中逐步锁定 received  
- pending `MARKET` / pegged  
- **不**标记 production-ready  
