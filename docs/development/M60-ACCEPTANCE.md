# M60 验收记录 — Spot OPOCO

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `POST /api/v3/orderList/opoco` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| working | `BUY` + `LIMIT`/`LIMIT_MAKER`，立即入簿 |
| pendingAbove | `SELL` LIMIT/LIMIT_MAKER，初始 unsized `PENDING_NEW` |
| pendingBelow | `SELL` stop-limit，初始 unsized `PENDING_NEW` |
| 无 pendingQuantity | working 完全成交后两腿同 qty（LOT_SIZE 下取整） |
| 共享冻结 | 两腿共享一笔 base reservation（received 不可双倍冻） |
| 方向 | working=`BUY`，pending=`SELL` |

需 `otoAllowed` + `opoAllowed` + `ocoAllowed`。

## 已交付

- `V23__opoco_order_lists.sql`
- `OrderService.placeOpoco` + OPOCO sizing/共享冻结
- `POST /api/v1/orderList/opoco`
- 单测 `OpocoPlaceValidationTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OpocoPlaceValidationTest`（2） | PASS |
| OPO/OTO 回归单测 | PASS |
| 非法 workingSide=`SELL` → `INVALID_SIDE` | PASS |
| 实机 place：3 腿，两 pending `origQty=0` | PASS |
| 实机 working 成交后 above=`NEW` / below=`PENDING_TRIGGER` qty=`0.01` | PASS |
| 冒烟汇总 | PASS（`M60_SMOKE_PASS=True`） |

## 范围外

- pegged / trailing pending  
- 成交过程逐步锁定  
- **不**标记 production-ready  
