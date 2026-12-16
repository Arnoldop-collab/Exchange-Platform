# M62 验收记录 — MAX_NUM_ICEBERG_ORDERS + 架构文档刷新

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `MAX_NUM_ICEBERG_ORDERS`；本仓架构/核心链路文档 |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| `MAX_NUM_ICEBERG_ORDERS` | 同账户同交易对，未完结且 `iceberg_qty IS NOT NULL` 的订单数上限 |
| LOCAL 默认 | `maxNumIcebergOrders=5`（`IcebergRules.DEFAULT_MAX_NUM_ICEBERG_ORDERS`） |
| 时机 | `IcebergRules` 校验通过后、reserve/落库前计数拒绝 |
| exchangeInfo | `filters[]` 含 `MAX_NUM_ICEBERG_ORDERS` |

## 已交付

- `OpenOrderLimits.assertIcebergWithinLimit` + OMS `countOpenIcebergOrders`
- `SymbolCatalog` 过滤器声明
- 架构文档：`ARCH-001` / Blueprint / `ARCH-015` / 面试手册核心链路与技术栈刷新至 M62

## 已验证

| 用例 | 结果 |
|------|------|
| `OpenOrderLimitsTest` / `ExchangeInfoCapabilitiesTest` / `IcebergRulesTest` | PASS |
| `exchangeInfo` 含 `MAX_NUM_ICEBERG_ORDERS=5` | PASS |
| 同账户同交易对第 6 笔 iceberg → `MAX_NUM_ICEBERG_ORDERS` | PASS |
| 冒烟汇总 | PASS（`M62_SMOKE_PASS=True`） |
| 架构文档刷新（ARCH-001/003/015、Blueprint、面试手册） | 已落盘 |

## 范围外

- 按交易对可配置 DB 列（当前 LOCAL 常量）  
- GTD / secret KMS / 合约  
- **不**标记 production-ready  
