# M26 验收记录 — STOP_LOSS / TAKE_PROFIT（市价条件单）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `STOP_LOSS` / `TAKE_PROFIT`（LAST_PRICE） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 类型 | 触发（LAST） | 触发后 |
|------|--------------|--------|
| STOP_LOSS SELL | last ≤ stopPrice | MARKET IOC |
| STOP_LOSS BUY | last ≥ stopPrice | MARKET IOC |
| TAKE_PROFIT SELL | last ≥ stopPrice | MARKET IOC |
| TAKE_PROFIT BUY | last ≤ stopPrice | MARKET IOC |

- 接受态 `PENDING_TRIGGER`（不进簿，已冻结）
- 触发链路复用 `LastPriceUpdatedEvent` → `activateStops`
- 下单时若 LAST 已落入触发带，立即激活（对标 Spot）
- LAST 取自已结算 `trades`（优先于异步 `market_ticker`）
- LOCAL 仅支持 `quantity`（不含 quoteOrderQty）

## 已交付

- `StopTriggerRules` 扩展市价条件类型
- OMS 下单 / 激活 MARKET IOC
- 清算对 `tradeId` 碰撞拒静默跳过（`TRADE_ID_COLLISION`）
- 前端 `STOP_LOSS` / `TAKE_PROFIT`
- 单测：`StopTriggerRulesTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `StopTriggerRulesTest` | PASS |
| 实机 STOP_LOSS → PENDING_TRIGGER → 穿价触发 FILLED | PASS（`STOP_MARKET_PASS=True`） |
| 实机 LAST 已触及时立即 FILLED | PASS |

## 范围外

- trailing stop、quoteOrderQty 条件市价  
- **不**标记 production-ready  
