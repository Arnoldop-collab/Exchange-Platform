# M33 验收记录 — ticker/24hr 全市场

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/ticker/24hr`（可选 `symbol` / `symbols`） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 接口 | 行为 |
|------|------|
| `GET /ticker/24hr?symbol=` | 单交易对对象（与 M6 兼容） |
| `GET /ticker/24hr` | 全部 `market_ticker` 数组 |
| `GET /ticker/24hr?symbols=["BTCUSDT","ETHUSDT"]` | 过滤后的数组；与 `symbol` 互斥 |

## 已交付

- `MarketDataService.tickers24hr` / 批量过滤
- `MarketDataController` 参数互斥校验 + `symbols` JSON 解析单测
- 前端 `ticker24hr` / `ticker24hrAll` / 顶栏 Mkts 计数

## 已验证

| 用例 | 结果 |
|------|------|
| `Ticker24hrSymbolsParseTest` | PASS（与 AvgPriceTest 同批） |
| 实机 单/全/批量 24hr | PASS（BTCUSDT + allCount≥1 + symbols 过滤 + 互斥 400） |
| `npm run build` | PASS |

## 范围外

- `type=MINI` / `ticker/tradingDay` / 权重分级  
- **不**标记 production-ready  
