# M12 验收记录 — quoteOrderQty + 多周期 K 线

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `quoteOrderQty` MARKET BUY + 公开 klines intervals 子集 |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 能力 | 行为 |
|------|------|
| `quoteOrderQty` MARKET BUY | 按报价预算吃 ask；按价向下取整 base，不超支；不挂簿；剩余报价预算 → `expired` |
| MARKET SELL + quote | 拒绝（本里程碑仅 BUY） |
| 与 `quantity` 同传 | 拒绝 |
| 多周期 K 线 | 成交投影写入 `1m/5m/15m/1h`；非法 interval → `INVALID_INTERVAL` |

## 已交付

### 撮合 / OMS
- `SymbolMatcher.placeMarketByQuote` + Journal `PLACE_MARKET_QUOTE`
- OMS：`type=MARKET` + `quoteOrderQty`（BUY）；按预算+手续费缓冲冻结；成交后释放剩余
- `MatchingClient` / `MatchingController` 传递 `quoteOrderQty`

### 行情 / 前端
- `KlineInterval` + 成交多周期 upsert
- `GET /api/v1/klines/intervals`
- 交易页：周期切换；MARKET BUY「by quote」

## 已验证

| 用例 | 结果 |
|------|------|
| `MarketQuoteMatchingTest` | PASS |
| `MarketMatchingTest` / TIF 回归 | PASS |
| `KlineIntervalTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| `npm run build` | PASS |
| 实机双账户：LIMIT SELL + MARKET BUY `quoteOrderQty=1000` → `FILLED` exec≈0.02 | PASS |
| 实机 `cummulativeQuoteQty` 对齐预算；BUY 侧 `frozen=0` | PASS |
| 实机 `klines` `1m/5m/15m/1h` 有数据；`3m` → HTTP 400 | PASS |

## 范围外

- quoteOrderQty SELL、GTX/冰山、全量 Binance intervals  
- MFA / 限频 / 深度图专页  
- **不**标记 production-ready  
