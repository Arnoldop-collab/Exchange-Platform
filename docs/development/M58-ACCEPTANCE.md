# M58 验收记录 — Spot trailing stop（trailingDelta）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `trailingDelta`（BIP）+ `TRAILING_DELTA` 过滤器 |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| `trailingDelta` | BIP 整数；1 BIP = 0.01% |
| 可选 `stopPrice` | 有则先按条件单规则 arm；无则下一笔 last 价 arm |
| SELL | 跟踪最高价，回撤达 delta 触发 |
| BUY | 跟踪最低价，反弹达 delta 触发 |
| 同 tick | arm 当 tick 不触发；下一 tick 才可 callback |

LOCAL `TRAILING_DELTA`：above/below 均 `[10, 2000]`；`allowTrailingStop=true`。

## 已交付

- Flyway `V21__trailing_stop.sql`（`trailing_delta` / `trail_extreme` / `trailing_armed`）
- `TrailingStopRules` + place / `activateStops` 接线
- `exchangeInfo`：`allowTrailingStop` + `TRAILING_DELTA` filter
- 单测：规则 / 下单校验 / exchangeInfo

## 已验证

| 用例 | 结果 |
|------|------|
| `TrailingStopRulesTest`（5） | PASS |
| `TrailingStopPlaceValidationTest`（2） | PASS |
| `ExchangeInfoCapabilitiesTest`（3） | PASS |
| exchangeInfo `allowTrailingStop` + `TRAILING_DELTA` | PASS |
| `order/test` LIMIT+trailing → `TRAILING_DELTA` | PASS |
| `order/test` delta=5 → 越界 `TRAILING_DELTA` | PASS |
| 实机 `STOP_LOSS`+`trailingDelta=100` → `PENDING_TRIGGER` | PASS |
| 实机 arm 后回撤触发 → `FILLED`（orders 196/201） | PASS |
| 冒烟汇总 | PASS（`M58_SMOKE_PASS=True`） |

## 范围外

- OCO/OTO 腿带 trailing  
- 合约 trailing / 强平  
- **不**标记 production-ready  
