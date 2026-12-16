# M38 验收记录 — PERCENT_PRICE avgPriceMins

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `PERCENT_PRICE.avgPriceMins` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|------|------|
| `symbols.avg_price_mins` | Flyway V15；BTCUSDT LOCAL 默认 `5` |
| `avgPriceMins = 0` | 参考价 = 盘口/最新价（M24 行为） |
| `avgPriceMins > 0` | 优先用近 N 分钟 tape VWAP；无成交则回退盘口/最新价 |
| `exchangeInfo` | `PERCENT_PRICE` / `MIN_NOTIONAL` 暴露 `avgPriceMins` |

## 已交付

- `PercentPriceReference` + 单测
- `OrderService.percentPriceReference` / `volumeWeightedAvg`
- `SymbolRules.avgPriceMins` + catalog

## 已验证

| 用例 | 结果 |
|------|------|
| `PercentPriceReferenceTest` + 过滤器相关单测 | PASS |
| 实机 exchangeInfo avgPriceMins=5 | PASS |
| 实机限价带拒绝/接受 | PASS（`AVG_PRICE_MINS_PASS=True`，无 VWAP 时回退盘口 ref） |
| `mvn package` / Flyway V15 | PASS |

## 范围外

- MIN_NOTIONAL 按 VWAP 估值市价单、可配置日历窗  
- **不**标记 production-ready  
