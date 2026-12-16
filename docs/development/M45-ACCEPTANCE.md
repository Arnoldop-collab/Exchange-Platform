# M45 验收记录 — GET /ticker 滚动窗

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/ticker` |
| 服务 | core `:18091`（LOCAL tape） |

## 语义

| 参数 | 行为 |
|------|------|
| `symbol` / `symbols` | 二者恰选其一；最多 100 |
| `windowSize` | 默认 `1d`；`1m-59m` / `1h-23h` / `1d-7d`；不可组合 |
| `type` | `FULL`（默认）/ `MINI` |
| `openTime` | `closeTime - window` 后向下取整到分钟起点（可比请求窗宽至多 ~59s） |

## 已交付

- `RollingWindowTicker` + `MarketDataService.rollingWindowTicker(s)`
- `GET /api/v1/ticker`（与 `/ticker/{symbol}` 并存）
- 前端 `tickerRolling` / `tickerRollingSymbols`
- 单测 `RollingWindowTickerTest`（含币安公开示例对齐）

## 已验证

| 用例 | 结果 |
|------|------|
| `RollingWindowTickerTest` | PASS（含币安 1d 示例 openTime） |
| FULL 1h / MINI 5m / symbols 批量 | PASS |
| 缺参 / 非法 windowSize / 旧 `/ticker/{symbol}` | PASS（400 / 400 / 200） |
| `npm run build` | PASS |
| 冒烟汇总 | PASS（`M45_SMOKE_PASS=True`） |

## 范围外

- `symbolStatus` 过滤、请求权重精确计费、WS 滚动窗流  
- **不**标记 production-ready  
