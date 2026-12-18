# M93 验收记录 — Spot Convert limit 订单

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v1/convert/limit/placeOrder` / `cancelOrder`；`GET queryOpenOrders` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| placeOrder | 冻结 `fromAsset`；默认 `PROCESS`；市价已触达则立即成交 |
| cancelOrder | 仅 `PROCESS`；解冻；`CANCELED` |
| queryOpenOrders | 返回 `PROCESS`；过期→`EXPIRED` 并解冻 |
| fill (ops) | 触达限价或 `force=true` → `convertSpot` → `SUCCESS` |
| 比率 | LOCAL BTC 枢轴模拟价，非实时行情 |

## 已交付

- Flyway `V45__convert_limit_orders.sql`
- `ConvertService` place/cancel/query/fill + Controller + 限频

## 已验证

| 用例 | 结果 |
|------|------|
| `ConvertServiceTest` / RateLimit | PASS |
| 冒烟：place PROCESS → query → cancel；force fill SUCCESS | PASS（`M93_SMOKE_PASS=True`） |

## 范围外

- 实时 RFQ / 外部做市  
- FUNDING/EARN 组合钱包  
- **不**标记 production-ready  
