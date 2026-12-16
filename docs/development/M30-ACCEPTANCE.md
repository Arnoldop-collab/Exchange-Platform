# M30 验收记录 — K 线周期扩展

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot kline `interval` 公开命名（UTC） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| interval | 分桶 |
|----------|------|
| 1m / 3m / 5m / 15m / 30m / 1h / 2h / 4h | 固定秒长对齐 epoch |
| 1d | UTC 自然日 00:00 |
| 1w | UTC 周一 00:00（`previousOrSame(MONDAY)`） |

- `GET /klines/intervals` 返回完整 LOCAL 列表
- 新成交对 **全部** SUPPORTED 周期 upsert（既有 `MarketDataService` 循环）
- 历史成交不自动回填新周期（范围外）

## 已交付

- `KlineInterval` 扩展 + 单测
- 前端周期选择器

## 已验证

| 用例 | 结果 |
|------|------|
| `KlineIntervalTest` | PASS |
| `GET /klines/intervals` 含 3m/4h/1d/1w | PASS |
| 成交后 3m/1d/1w 可查 | PASS（`KLINE_INTERVAL_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- 1M 月线、历史全量重投影、非 UTC 交易所时区  
- **不**标记 production-ready  
