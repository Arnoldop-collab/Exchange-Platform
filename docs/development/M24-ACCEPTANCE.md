# M24 验收记录 — PERCENT_PRICE 盘前过滤器

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `PERCENT_PRICE`（exchangeInfo + 下单校验） |
| 服务 | matching `:18092`、core `:18091` |

## 语义

- `ref * multiplierDown ≤ price ≤ ref * multiplierUp`
- `ref`：对手盘最优价 → 中间价 → `market_ticker.last_price`
- 无参考价时跳过（允许冷启动首挂）
- 默认 `multiplierUp=5`、`multiplierDown=0.2`（`symbols` 可配）
- 校验在 ledger reserve 之前；失败码 `PERCENT_PRICE`

## 已交付

- `V13__percent_price_filter.sql`
- `PreTradeFilters.applyPercentPriceFilter`
- `exchangeInfo` 增加 `PERCENT_PRICE` filter
- 单测：`PreTradeFiltersTest` 百分比带

## 已验证

| 用例 | 结果 |
|------|------|
| `PreTradeFiltersTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| 实机：参考价存在时越界拒单（`PERCENT_PRICE`） | PASS |
| `exchangeInfo` 含 PERCENT_PRICE multipliers | PASS |

## 范围外

- `avgPriceMins` 加权均价窗、独立 risk 服务  
- **不**标记 production-ready  
