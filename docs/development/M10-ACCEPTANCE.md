# M10 验收记录 — LIMIT IOC / FOK

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot 公开 `timeInForce`：GTC / IOC / FOK（LIMIT） |
| 服务 | matching-core `:18092`、exchange-core `:18091` |

## 语义

| TIF | 行为 |
|-----|------|
| GTC | 未成交部分挂簿（原有） |
| IOC | 能成交多少算多少；剩余 **不挂簿**，标记 `expired`，OMS → `EXPIRED` 并释放剩余冻结 |
| FOK | 不能一次性全部成交则 **零成交** 并 `EXPIRED`；能全成则全成且不挂簿 |

## 已交付

- `TimeInForce` + `SymbolMatcher.placeLimit(..., tif)`
- Journal `PLACE` 带 `tif`（缺省/旧日志按 GTC）
- OMS 受理 GTC/IOC/FOK；`MatchingClient` 传 `tif`
- 前端交易页 TIF 选择

## 已验证

| 用例 | 结果 |
|------|------|
| `TimeInForceMatchingTest`（IOC 部分/无流动性、FOK 不足/足量） | PASS |
| `OrderBookMatchingTest` / STP / JournalReplay | PASS |
| 实机 IOC 部分成交 → `EXPIRED` + `executedQty>0`，剩余不解冻挂簿 | PASS |
| 实机 FOK 不足 → `EXPIRED` exec=0；足量 → `FILLED`；`frozen=0` | PASS |

## 范围外

- MARKET 单、GTX/冰山、QuoteOrderQty  
- **不**标记 production-ready  
