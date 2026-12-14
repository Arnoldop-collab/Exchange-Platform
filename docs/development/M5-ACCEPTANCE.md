# M5 验收记录 — 清算补强与币安风格成交查询

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-15 |
| 服务 | exchange-core `:18091`、matching-core `:18092` |
| 对标 | Binance Spot `myTrades` / `openOrders` / `allOrders` / `order` 字段风格 |

## 已验证

| 用例 | 结果 |
|------|------|
| Flyway `V5__clearing_enrich.sql`（maker/taker fee） | PASS |
| `ClearingFees` 单测 | PASS |
| 成交后写入 `maker_fee` / `taker_fee` / `fee_asset` | PASS |
| 全成后释放剩余冻结（价格改善 / fee buffer） | PASS |
| 部分成交 → `PARTIALLY_FILLED` → 撤单解冻 | PASS |
| `GET /api/v1/myTrades`（`isBuyer`/`isMaker`/`commission`/`quoteQty`/`time`） | PASS |
| `GET /api/v1/orders/{id}/trades` | PASS |
| 订单 JSON：`timeInForce` / `cummulativeQuoteQty` / `transactTime` | PASS |
| 路径别名：`/order`、`/openOrders`、`/allOrders`、`/myTrades` | PASS |

## 资金轨迹样例（价格改善）

1. Buyer 充值 `100000 USDT`，LIMIT 买 `50000 x 0.01`（冻结 `500.5`含 taker fee）
2. Seller 挂 `49000 x 0.01`，买方吃单成交价 `49000`
3. 扣款 `490 + 0.49`，剩余冻结释放 → USDT available=`99509.51` / frozen=`0`
4. `myTrades`：`isBuyer=true`、`isMaker=false`、`commission=0.49`、`commissionAsset=USDT`

## 部分成交样例

1. Seller `SELL 50000 x 0.02`，Buyer 吃 `0.01` → Seller `PARTIALLY_FILLED`
2. 撤剩余 → `CANCELED`，BTC frozen=`0`，available=`0.99`

## 范围说明

- 本阶段补强清算审计字段与账户成交查询，API 命名/响应对标 Binance Spot 公开文档风格
- 尚未实现：MARKET/IOC/FOK、批量撤单、`userDataStream`、公开行情 WS（见 M6 / PRD-006）
