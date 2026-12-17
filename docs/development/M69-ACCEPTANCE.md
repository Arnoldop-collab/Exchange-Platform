# M69 验收记录 — Spot EXPIRED_IN_MATCH + preventedQuantity

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot STP 过期状态 `EXPIRED_IN_MATCH`、字段 `preventedQuantity` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 状态 | STP（EXPIRE_* / DECREMENT）导致的订单过期 → `EXPIRED_IN_MATCH`（非 GTD/IOC 的 `EXPIRED`） |
| Maker | STP 移除的 resting maker → `EXPIRED_IN_MATCH` + 释放冻结 |
| 字段 | `orders.prevented_qty` 投影为 `preventedQuantity`（>0 时出现在 RESULT/FULL） |
| 响应 | `PUT/POST` 订单投影与查询均可见 |

## 已交付

- `OrderStatus.EXPIRED_IN_MATCH` 状态机
- OMS STP 过期路径与 maker `expireOneDueToStp`
- `OrderView.preventedQuantity` + `NewOrderRespTypes` 投影

## 已验证

| 用例 | 结果 |
|------|------|
| `OrderStatusTest` EXPIRED_IN_MATCH | PASS |
| `NewOrderRespTypesTest` / 查询相关单测 | PASS |
| DECREMENT 同账户：taker=`EXPIRED_IN_MATCH`，含 `preventedQuantity` | PASS |
| 冒烟汇总 | PASS（`M69_SMOKE_PASS=True`） |

## 范围外

- `TRANSFER` / tradeGroupId  
- executionReport 全量 STP 字段集  
- **不**标记 production-ready  
