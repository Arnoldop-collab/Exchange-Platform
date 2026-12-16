# M47 验收记录 — GET /order + bookTicker 批量

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/order`、`GET /api/v3/ticker/bookTicker` |
| 服务 | core `:18091`、matching `:18092` |

## 语义

### Query order

| 参数 | 行为 |
|------|------|
| `symbol` | 必填；与订单 symbol 不一致 → 404 |
| `orderId` / `origClientOrderId` | 至少其一；二者同传时须指向同一单，否则 400 |

### bookTicker

| 参数 | 行为 |
|------|------|
| `symbol` | 单对象 |
| `symbols` | JSON 数组（≤100）→ 数组 |
| 二者皆省 | 全部 `TRADING` 交易对 → 数组 |
| 二者同传 | 400 |

## 已交付

- `OrderService.query` / `GET /api/v1/order`
- `bookTickers` / `bookTickersAll`
- 前端 `queryOrder` / `bookTickerAll` / `bookTickerSymbols`
- 单测 `OrderQueryTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OrderQueryTest` | PASS |
| query orderId / origClientOrderId / 双 ID 一致 | PASS |
| 双 ID 不一致 → `ORDER_ID_MISMATCH`；错 symbol → 404 | PASS |
| bookTicker 单标 / 全市场 / symbols / 互斥 | PASS |
| `npm run build` | PASS |
| 冒烟汇总 | PASS（`M47_QUERY_PASS=True`） |

## 范围外

- `symbolStatus` 过滤、DELETE /order 查询参撤单别名  
- **不**标记 production-ready  
