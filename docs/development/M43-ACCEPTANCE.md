# M43 验收记录 — GET /ticker/tradingDay

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/ticker/tradingDay` |
| 服务 | core `:18091`（LOCAL `market_trade_tape`） |

## 语义

| 参数 / 字段 | 行为 |
|-------------|------|
| `symbol` / `symbols` | 二者恰选其一；`symbols` 最多 100 |
| `timeZone` | `0` / `8` / `-1:00` / `05:45`；按该偏移取自然日窗口 |
| `type` | `FULL`（默认）含涨跌幅/VWAP/id/count；`MINI` 精简 |
| 聚合 | 当日 tape：OHLC、volume、quoteVolume、weightedAvgPrice |

## 已交付

- `TradingDayTicker` + `MarketDataService.tradingDayTicker(s)`
- `GET /api/v1/ticker/tradingDay`
- 前端 `tickerTradingDay` / `tickerTradingDaySymbols`
- 单测 `TradingDayTickerTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `TradingDayTickerTest` | PASS |
| FULL / MINI 单 symbol | PASS |
| symbols 批量 + timeZone=8 | PASS |
| 缺参 / symbol+symbols 同传 | PASS（400） |
| 实机冒烟 | PASS（`M43_SMOKE_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- `symbolStatus` 过滤、请求权重精确计费  
- **不**标记 production-ready  
