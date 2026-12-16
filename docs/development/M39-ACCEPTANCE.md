# M39 验收记录 — 下单级 selfTradePreventionMode

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot 下单字段 `selfTradePreventionMode` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 值 | 行为 |
|------|------|
| 缺省 / null | 使用引擎配置 `matching.stp-mode`（默认 `EXPIRE_TAKER`） |
| `NONE` | 允许同账户自成交（LOCAL） |
| `EXPIRE_TAKER` | 触及自有挂单时吃单过期 |
| `EXPIRE_MAKER` | 撤销会自成交的挂单，吃单继续 |
| `EXPIRE_BOTH` | 撤挂单并过期吃单 |

非法值 → `INVALID_STP_MODE`。订单持久化列 `self_trade_prevention_mode`（V16）。

## 已交付

- 撮合：`SymbolMatcher` / `MatchingEngine` 按单 STP 覆盖引擎默认
- OMS：下单字段规范化 + 透传 matching PlaceRequest
- 单测：引擎默认被订单级 `EXPIRE_MAKER` 覆盖

## 已验证

| 用例 | 结果 |
|------|------|
| `SelfTradePreventionTest`（含 per-order override） | PASS |
| `SelfTradePreventionModeTest` + 守卫单测 | PASS |
| 实机非法 STP / EXPIRE_TAKER / EXPIRE_MAKER | PASS（`ORDER_STP_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- journal 回放写入订单级 STP（回放仍按引擎默认）  
- **不**标记 production-ready  
