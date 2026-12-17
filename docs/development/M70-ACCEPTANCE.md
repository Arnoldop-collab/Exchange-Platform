# M70 验收记录 — Spot myFilters / MAX_ASSET

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `GET /api/v3/myFilters`；账户级 `MAX_ASSET`（不在 exchangeInfo） |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 查询 | `GET /api/v1/myFilters?symbol=` 返回 exchangeFilters / symbolFilters / assetFilters / rateLimits |
| MAX_ASSET | 账户级单笔上限；仅 myFilters 可见；表 `account_max_asset_filters` |
| 下单 | `prepareValidatedOrder` 校验 base qty / quote notional / quoteOrderQty |
| LOCAL | `POST /api/v1/account/maxAsset` 写入上限（冒烟/实验） |
| 权重 | myFilters REQUEST_WEIGHT = 40 |

## 已交付

- Flyway `V29__account_max_asset_filters.sql`
- `MaxAssetRules` + `MyFiltersService`
- `OrderController` GET myFilters / POST account/maxAsset
- `OrderService` 下单路径强制 MAX_ASSET

## 已验证

| 用例 | 结果 |
|------|------|
| `MaxAssetRulesTest` / `ExchangeInfoCapabilitiesTest` / OMS 守卫单测 | PASS |
| 冒烟：空 assetFilters → upsert → myFilters 含 MAX_ASSET | PASS |
| 冒烟：qty 超限 → `MAX_ASSET`；限内下单成功 | PASS（`M70_SMOKE_PASS=True`） |

## 范围外

- 多实例共享账户过滤器缓存  
- 管理端批量风控 UI  
- **不**标记 production-ready  
