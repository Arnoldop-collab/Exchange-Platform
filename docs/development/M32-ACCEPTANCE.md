# M32 验收记录 — avgPrice / ticker/price

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/avgPrice`、`GET /api/v3/ticker/price` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 接口 | 行为 |
|------|------|
| `GET /avgPrice?symbol=&mins=` | 近 `mins`（默认 5，上限 60）分钟成交量加权均价；无成交 → `NO_TRADES` |
| `GET /ticker/price?symbol=` | 最新成交价 |
| `GET /ticker/price` | 全部有 last 的交易对数组 |

## 已交付

- `AvgPrice` VWAP 构建器 + 单测
- `MarketDataService` / REST（含公开白名单 `/avgPrice`）
- 前端顶栏 Avg5m

## 已验证

| 用例 | 结果 |
|------|------|
| `AvgPriceTest` | PASS（`mvn -pl exchange-core -am test -Dtest=AvgPriceTest`） |
| 实机 avgPrice / ticker/price | PASS（`avg mins=60` VWAP + `ticker/price` BTCUSDT + 全市场数组） |
| `npm run build` | PASS（`tsc -b && vite build`） |

## 范围外

- 可配置加权窗与交易所日历、无成交时回退 mid  
- **不**标记 production-ready  
