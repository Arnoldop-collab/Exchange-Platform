# M29 验收记录 — bookTicker 最优买卖价

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/ticker/bookTicker` + `<symbol>@bookTicker` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 通道 | 载荷 |
|------|------|
| REST `GET /api/v1/ticker/bookTicker?symbol=` | `bidPrice`/`bidQty`/`askPrice`/`askQty` |
| WS `btcusdt@bookTicker` | `e=bookTicker`, `b/B/a/A`, `u`=`lastUpdateId` |

- 盘口变更（`BookChangedEvent` / 成交推送 depth）时同步广播 bookTicker
- 空簿时 bid/ask 为 null

## 已交付

- `BookTicker` 构建器 + 单测
- `MarketDataService.bookTicker` / WS 推送
- 前端 REST + WS 订阅与顶栏 Bid/Ask

## 已验证

| 用例 | 结果 |
|------|------|
| `BookTickerTest` | PASS |
| REST bookTicker 与盘口一致 | PASS（`BOOK_TICKER_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- 全市场 bookTicker 数组接口、加权均价 ticker  
- **不**标记 production-ready  
