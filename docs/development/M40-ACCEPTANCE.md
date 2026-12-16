# M40 验收记录 — K线 1M / uiKlines

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `1M` interval、`GET /api/v3/uiKlines` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 项 | 行为 |
|------|------|
| `1M` | UTC 自然月开盘（当月 1 日 00:00） |
| `1m` | 一分钟（与 `1M` 区分大小写） |
| `GET /uiKlines` | 与 `/klines` 同语义别名 |

## 已交付

- `KlineInterval` 月线分桶 + 单测
- 公开白名单 `/uiKlines`
- 前端周期选择增加 `1M`

## 已验证

| 用例 | 结果 |
|------|------|
| `KlineIntervalTest` | PASS |
| 实机 intervals / klines?interval=1M / uiKlines | PASS（`KLINE_1M_PASS=True`；1M 可空数组） |
| `npm run build` | PASS |

## 范围外

- 历史 K 线回填作业、更多冷门 interval  
- **不**标记 production-ready  
