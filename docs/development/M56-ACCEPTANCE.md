# M56 验收记录 — exchangeInfo Spot 能力标志

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/exchangeInfo` symbol 能力字段 |
| 服务 | core `:18091` |

## 语义

每个 `symbols[]` 条目补充 LOCAL 已实现能力声明：

| 字段 | LOCAL 值 |
|------|----------|
| `orderTypes` | LIMIT / LIMIT_MAKER / MARKET / STOP_* / TAKE_PROFIT_* |
| `ocoAllowed` / `otoAllowed` / `otocoAllowed` | true |
| `opoAllowed` / `allowTrailingStop` / `icebergAllowed` | false |
| `quoteOrderQtyMarketAllowed` / `cancelReplaceAllowed` | true |
| `isSpotTradingAllowed` | status=`TRADING` |
| `isMarginTradingAllowed` | false |
| `permissions` | `["SPOT"]` |
| `defaultSelfTradePreventionMode` | `EXPIRE_TAKER` |
| `allowedSelfTradePreventionModes` | NONE / EXPIRE_* |

另支持 `symbols=["BTCUSDT",...]`；与 `symbol` 同传 → `INVALID_PARAMS`。顶层增加空 `exchangeFilters`。

## 已交付

- `SymbolCatalog.toExchangeSymbol` 能力字段
- `exchangeInfo(symbol, symbols)` + `parseSymbolsJson`
- 单测 `ExchangeInfoCapabilitiesTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `ExchangeInfoCapabilitiesTest` | PASS |
| `GET /exchangeInfo?symbol=BTCUSDT` 能力标志 | PASS |
| `symbols=["BTCUSDT"]` | PASS |
| `symbol`+`symbols` 同传 → 400 | PASS |
| 冒烟汇总 | PASS（`M56_SMOKE_PASS=True`） |

## 范围外

- OPO / trailing / iceberg 真实交易路径  
- 合约 / margin permissions  
- **不**标记 production-ready  
