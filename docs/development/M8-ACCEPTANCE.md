# M8 验收记录 — 盘前过滤器 + exchangeInfo

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | 币安 Spot 公开 `exchangeInfo` filters；ARCH-015 |
| 服务 | exchange-core `:18091` |

## 已交付

| 能力 | 说明 |
|------|------|
| `PRICE_FILTER` | `tickSize` / minPrice=tick；非法价拒绝 |
| `LOT_SIZE` | `stepSize` + `minQty`；非法数量拒绝 |
| `MIN_NOTIONAL` | `price * qty` 下限 |
| 拒绝路径 | 过滤器在 `ledger.reserve` **之前**；失败无冻结 |
| `GET /api/v1/exchangeInfo` | 公开；`symbols[].filters[]` |
| `GET /api/v1/markets` | 补全 `priceTick` / `qtyStep` |

## 已验证（真实执行）

| 用例 | 结果 |
|------|------|
| `PreTradeFiltersTest` 矩阵（合法/tick/step/minQty/minNotional/不静默抹平） | PASS |
| `OrderServiceFilterGuardTest`（非法单 `reserve` never） | PASS |
| 既有 OrderStatus / Money / Ledger / Clearing 单测 | PASS |
| 实机 `GET /exchangeInfo?symbol=BTCUSDT` 返回 3 filters | PASS |
| 实机非法 tick → `PRICE_FILTER` 400，余额 `frozen=0` | PASS |
| 实机合法 LIMIT → `NEW` | PASS |

## 范围外

- MARKET / IOC / FOK、PERCENT_PRICE、MAX_NUM_*  
- 独立 risk 微服务、限频、黑名单  
- **不**标记 production-ready  

## 运行提示

```text
GET http://127.0.0.1:18091/api/v1/exchangeInfo
GET http://127.0.0.1:18091/api/v1/exchangeInfo?symbol=BTCUSDT
```
