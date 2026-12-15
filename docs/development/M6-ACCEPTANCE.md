# M6 验收记录 — 行情与 Outbox

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-15 |
| 服务 | exchange-core `:18091`、matching-core `:18092` |
| 对标 | PRD-006、ARCH-005、ARCH-012；Binance Spot ticker/depth/klines/WS 风格 |

## 已验证（真实执行）

| 用例 | 结果 |
|------|------|
| Flyway `V6__outbox_market.sql` | PASS |
| 清算同事务写入 `TRADE_SETTLED` outbox → relay → market 投影 | PASS |
| 买卖成交后双方 `FILLED` | PASS |
| `GET /api/v1/ticker/{symbol}` source=LOCAL + lastPrice | PASS |
| `GET /api/v1/depth?symbol=` 来自撮合簿 | PASS |
| `GET /api/v1/trades/public` | PASS |
| `GET /api/v1/klines?interval=1m` | PASS |
| `GET /api/v1/myTrades` | PASS |
| `POST /api/v1/ops/reconciliation/run` balanced=true | PASS |

## 全链路样例

1. Seller/Buyer 模拟充值 → LIMIT 交叉成交 `48000 x 0.01`  
2. 订单双方 `FILLED`  
3. Ticker `lastPrice=48000` / `source=LOCAL`  
4. 公开成交与 1m K 线更新  
5. 对账 `balanced=true`

## 设计要点

- 行情经 Outbox 异步投影，失败不回滚账本清算  
- 当前 relay 为 DB Outbox + 进程内事件（Kafka 后续增强）  
- WS：`/ws/v1/market` SUBSCRIBE（已实现；本轮以 REST 全链路为主验收）

## 范围外

- 多周期 K 线全集、ClickHouse、PUBLIC 外部行情、Kafka 投递证明  
