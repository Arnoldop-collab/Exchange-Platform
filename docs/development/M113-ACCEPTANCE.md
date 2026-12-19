# M113 验收记录 — Spot Asset Tags

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance Spot `GET /sapi/v1/spot/asset/tags`（MARKET_DATA） |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 列表 | ENABLED 资产；`trading` 恒 `true`；`tags` 无配置时为空数组 |
| tag 过滤 | 可选 `tag`：逗号分隔，OR 语义，首尾空白忽略 |
| ops | `POST /ops/spot/asset/tags` 整表替换单币 tags（空列表清空） |
| 权威 | 标签为展示元数据，不影响账本 |

## 已交付

- Flyway `V57__spot_asset_tags.sql`（表 `asset_spot_tags` + BTC/ETH/BNB/USDT 种子）
- `SpotAssetTagsService` / `SpotAssetTagsController`
- Security permitAll GET；限频 weight 对齐 delist/open-symbol

## 已验证

| 用例 | 结果 |
|------|------|
| `SpotAssetTagsServiceTest` | PASS |
| 冒烟：BNB tags；`tag=BSC` 仅 BNB；ops ETH→DeFi 过滤 | PASS（`M113_SMOKE_PASS=True`） |

## 范围外

- 主网标签运营后台  
- **不**标记 production-ready  
