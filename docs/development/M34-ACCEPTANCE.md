# M34 验收记录 — aggTrades / historicalTrades

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/aggTrades`、`GET /api/v3/historicalTrades` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 接口 | 行为 |
|------|------|
| `GET /historicalTrades?symbol=&limit=&fromId=` | 按 tape PK 返回；无 fromId 时最新在前；有 fromId 时 id≥fromId 升序 |
| `GET /aggTrades?symbol=&limit=&fromId=&startTime=&endTime=` | 同价+同 buyerMaker 连续合并；字段 a/p/q/f/l/T/m |

## 已交付

- `AggTrades` 合并器 + 单测
- `MarketDataService` / REST + 公开白名单
- 前端 API 封装

## 已验证

| 用例 | 结果 |
|------|------|
| `AggTradesTest` | PASS |
| 实机 historicalTrades / aggTrades | PASS（hist id/price + agg a/p/q/f/l + fromId 分页） |
| `npm run build` | PASS |

## 范围外

- 撮合引擎原生归集 ID、WS `@aggTrade` 流  
- **不**标记 production-ready  
