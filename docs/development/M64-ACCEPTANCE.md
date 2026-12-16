# M64 验收记录 — Spot PUT order amend

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `PUT /api/v3/order`（改价/改量，同 orderId） |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 范围 | 开仓 `LIMIT` / `LIMIT_MAKER`，状态 `NEW` / `PARTIALLY_FILLED` |
| TIF | `GTC` / `GTD` / `GTX` |
| 参数 | `price` 与/或 `quantity`（至少其一） |
| 数量 | `quantity >= executedQty`；剩余必须 > 0 |
| 簿上 | 先 cancel 再 place（**LOCAL 不保证时间优先**） |
| 资金 | 释放旧冻结 → 按剩余量重冻 |

## 已交付

- `AmendRules` + `OrderService.amend`
- `PUT /api/v1/order`
- `exchangeInfo.amendAllowed`

## 已验证

| 用例 | 结果 |
|------|------|
| `AmendRulesTest` / `ExchangeInfoCapabilitiesTest` | PASS |
| 无 price/qty → `PARAM_EXCEPTION` | PASS |
| PUT 改价：同 `orderId`，price 更新，status=NEW | PASS |
| `exchangeInfo.amendAllowed=true` | PASS |
| 冒烟汇总 | PASS（`M64_SMOKE_PASS=True`） |

## 范围外

- iceberg / 条件单 / orderList 腿改单  
- 同价减量保持时间优先（keep priority）→ 见 **M66**  
- **不**标记 production-ready  
