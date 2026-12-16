# M61 验收记录 — Spot icebergQty

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `icebergQty` + `ICEBERG_PARTS` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| `icebergQty` | 簿上可见切片；隐藏余量 |
| 切片耗尽 | 刷新下一片 `min(icebergQty, leaves)`，同价位队尾（失时间优先） |
| TIF | `GTC`（`LIMIT_MAKER` 除外） |
| `ICEBERG_PARTS` | `CEIL(qty/icebergQty) ≤ 10`（LOCAL） |

## 已交付

- 撮合 `BookOrder` 可见量 + 深度只用 `visibleQty`
- Flyway `V24__iceberg_orders.sql`
- `IcebergRules` + place/activate 接线 + `icebergAllowed` / `ICEBERG_PARTS`
- 单测 `IcebergMatchingTest` / `IcebergRulesTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `IcebergMatchingTest`（2） | PASS |
| `IcebergRulesTest` / `ExchangeInfoCapabilitiesTest` | PASS |
| `exchangeInfo`：`icebergAllowed` + `ICEBERG_PARTS` | PASS |
| 实机 place RESULT 含 `icebergQty` | PASS |
| 深度仅展示可见切片（qty=0.10 / iceberg=0.01 → 簿上 0.01） | PASS |
| 超 `ICEBERG_PARTS` → HTTP 400 `ICEBERG_PARTS` | PASS |
| 冒烟汇总 | PASS（`M61_SMOKE_PASS=True`） |

## 范围外

- `MAX_NUM_ICEBERG_ORDERS`  
- OCO/OTO 腿 iceberg  
- **不**标记 production-ready  
