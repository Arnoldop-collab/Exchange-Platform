# M4 验收记录 — 撮合引擎与成交清算

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-14 |
| 服务 | matching-core `:18092`、exchange-core `:18091` |

## 已验证

| 用例 | 结果 |
|------|------|
| 价格优先 + 时间优先 FIFO 订单簿单测 | PASS |
| `POST /api/v1/matching/place` / `cancel` / `books/{symbol}` | PASS |
| Flyway `V4__trades.sql` | PASS |
| OMS 下单后调用撮合；成交回写 `ClearingService` | PASS |
| 卖方挂 LIMIT → 买方吃单 → 双方 `FILLED` | PASS |
| 成交后 open orders 为空、订单簿 levels=0 | PASS |
| 买卖双方余额与手续费扣减正确 | PASS |
| 结算幂等键按 trade 分边（`:buy` / `:sell`） | PASS |

## 资金轨迹样例（E2E）

1. Seller 充值 `1 BTC`；Buyer 充值 `100000 USDT`
2. Seller `SELL BTCUSDT LIMIT 50000 x 0.01` → 挂单 `NEW`
3. Buyer `BUY BTCUSDT LIMIT 50000 x 0.01` → 成交
4. 双方订单 `FILLED`，`executedQty=0.01`，`cumQuote=500`
5. Seller：BTC available=`0.99`，USDT available=`499.50`（扣 maker 10bps）
6. Buyer：BTC available=`0.01`，USDT available=`99499.50`（扣 notional + taker 10bps）

## M4 范围说明

- matching-core 为独立进程内存订单簿；经 HTTP 命令接口与 OMS 交互（后续可换 Kafka）
- Core 内 `MatchingClient` + `ClearingService` 完成成交入账与订单状态推进
- 买单冻结含 taker fee buffer，避免结算时冻结不足
- 本阶段未做行情推送 / WS（M6）
