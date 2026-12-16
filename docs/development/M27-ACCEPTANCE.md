# M27 验收记录 — MAX_NUM_ORDERS / MAX_NUM_ALGO_ORDERS

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `exchangeInfo` filters `MAX_NUM_ORDERS` / `MAX_NUM_ALGO_ORDERS` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 过滤器 | 计数 | 拒绝码 |
|--------|------|--------|
| MAX_NUM_ORDERS | 账户+交易对下 `PENDING_TRIGGER`/`NEW`/`PARTIALLY_FILLED` | `MAX_NUM_ORDERS` |
| MAX_NUM_ALGO_ORDERS | 同上且 `ord_type` 为 STOP/TP（含 LIMIT/MARKET） | `MAX_NUM_ALGO_ORDERS` |

- 纯 MARKET（非 stop）不占用挂单名额（不挂簿）
- OCO：下单前预检 +2 open、+1 algo，避免半写入撮合
- 默认 BTCUSDT/ETHUSDT：`maxNumOrders=200`、`maxNumAlgoOrders=5`
- 拒绝发生在 reserve **之前**

## 已交付

- Flyway `V14__max_num_orders_filter.sql`
- `OpenOrderLimits` + OMS 计数校验
- `exchangeInfo` 暴露两过滤器
- 单测：`OpenOrderLimitsTest` 及过滤器护栏适配

## 已验证

| 用例 | 结果 |
|------|------|
| `OpenOrderLimitsTest` + filter guard 套件 | PASS |
| `exchangeInfo` 含 MAX_NUM_* | PASS |
| 实机 `MAX_NUM_ALGO_ORDERS` 拒单 | PASS |
| 实机 `MAX_NUM_ORDERS` 拒单 | PASS（`MAX_NUM_PASS=True`） |

## 范围外

- 按 side 的 openOrders 过滤、独立 risk 服务、MAX_NUM_ICEBERG_ORDERS  
- **不**标记 production-ready  
