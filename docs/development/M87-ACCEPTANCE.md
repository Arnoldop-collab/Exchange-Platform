# M87 验收记录 — Spot delist-schedule

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/spot/delist-schedule` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| GET | `[{delistTime, symbols[]}]`；读取前应用到期项 |
| 到期 | `symbols.status=BREAK`；撤销该对挂单（释放冻结） |
| 下单 | `SymbolCatalog.requireTrading` → `SYMBOL_HALTED` |
| LOCAL | `POST /ops/spot/delist-schedule` 登记 |

## 已交付

- Flyway `V42__spot_delist_schedule.sql`
- `DelistScheduleService` / `DelistScheduleController`
- 限频 weight LOCAL cap 40

## 已验证

| 用例 | 结果 |
|------|------|
| `DelistScheduleServiceTest` / `RateLimitServiceTest` | PASS |
| 冒烟：ETHUSDT 到期下架 → GET 可见 → 下单 `SYMBOL_HALTED`；未来计划不立即 applied | PASS（`M87_SMOKE_PASS=True`） |

## 范围外

- 自动多实例分布式调度锁  
- 合约/杠杆下架  
- **不**标记 production-ready  
