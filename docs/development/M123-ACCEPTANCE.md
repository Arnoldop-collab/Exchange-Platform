# M123 验收记录 — Spot dust-convert API

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `POST /sapi/v1/asset/dust-convert/query-convertible-assets`、`/dust-convert/convert` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| query | `targetAsset` 必填；LOCAL 支持 `BNB`/`BTC` 预览；投影 toTarget* 字段 |
| convert | 默认/`BNB` 结算（同源 `/asset/dust` 账本）；`BTC` 结算拒绝 |
| asset | 单币或逗号分隔列表；`clientId` → 幂等键 |
| accountType | `SPOT`（默认）/`FUNDING`；MARGIN 延后 |

## 已交付

- `DustService.queryConvertibleAssets` / `dustConvert`
- Controller + RateLimit 权重
- `DustServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `DustServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：query BNB + convert USDT | PASS（`M123_SMOKE_PASS=True`） |

## 范围外

- 真实多目标资产结算（BTC settle）  
- 合约模拟（继续延后至 M124+）  
- **不**标记 production-ready  
