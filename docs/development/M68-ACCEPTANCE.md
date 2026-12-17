# M68 验收记录 — Spot STP DECREMENT

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `selfTradePreventionMode=DECREMENT` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 触发 | 同账户将自成交时，按 taker 的 `DECREMENT` |
| 撮合 | 双方可用量各减 `min(taker,maker)`；较小方 expires；等量则双方移除 |
| 审计 | `preventedMatches` mode=`DECREMENT`；`myPreventedMatches` 可查 |
| OMS | `orders.prevented_qty`（V28）；仍挂簿 maker 重冻剩余量 |
| exchangeInfo | `allowedSelfTradePreventionModes` 含 `DECREMENT` |

## 已交付

- 撮合 `StpMode.DECREMENT` + `BookOrder.applyStpDecrement`
- OMS 允许 `DECREMENT`；开放 maker 同步 `prevented_qty`
- 单测 Scenario G（小 taker 过期、maker 留余量）

## 已验证

| 用例 | 结果 |
|------|------|
| `SelfTradePreventionTest` DECREMENT | PASS |
| `SelfTradePreventionModeTest` / `ExchangeInfoCapabilitiesTest` | PASS |
| 同账户 DECREMENT：taker EXPIRED，maker 仍挂、簿量减少 | PASS |
| `myPreventedMatches` mode=DECREMENT | PASS |
| 冒烟汇总 | PASS（`M68_SMOKE_PASS=True`） |

## 范围外

- `TRANSFER` / tradeGroupId  
- 状态字面 `EXPIRED_IN_MATCH`（LOCAL 仍用 `EXPIRED`）  
- **不**标记 production-ready  
