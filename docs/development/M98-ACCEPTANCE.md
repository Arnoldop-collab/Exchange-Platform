# M98 验收记录 — Spot open-symbol-list

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance Spot `GET /sapi/v1/spot/open-symbol-list` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| GET | `[{openTime, symbols[]}]`；仅未 applied；读取前应用到期项 |
| 登记 | 立即 `symbols.status=PRE_TRADING`（下单 `SYMBOL_HALTED`） |
| 到期 | `symbols.status=TRADING`；标记 applied |
| LOCAL | `POST /ops/spot/open-symbol-list` 登记 |

## 已交付

- Flyway `V49__spot_open_symbol_schedule.sql`
- `OpenSymbolListService` / `OpenSymbolListController`
- 限频 weight LOCAL cap 40

## 已验证

| 用例 | 结果 |
|------|------|
| `OpenSymbolListServiceTest` / `RateLimitServiceTest` | PASS |
| 冒烟：未来开盘→GET 可见→下单 HALTED；到期→TRADING | PASS（`M98_SMOKE_PASS=True`） |

## 范围外

- 自动多实例分布式调度锁  
- 合约/杠杆开盘  
- **不**标记 production-ready  
