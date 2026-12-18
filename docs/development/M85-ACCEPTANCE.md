# M85 验收记录 — Spot BNB Burn 偏好

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET|POST /sapi/v1/bnbBurn`；`GET /api/v3/account/commission` discount |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| GET bnbBurn | `{spotBNBBurn, interestBNBBurn}` |
| POST bnbBurn | 至少一项参数；持久化到 SPOT 账户 |
| commission | `spotBNBBurn=true` → discount `BNB` / `0.25` |
| interestBNBBurn | 仅存储；LOCAL 无杠杆利息扣款 |
| 结算 | **不**切换成交手续费资产（避免单边改清算协议） |

## 已交付

- Flyway `V40__account_bnb_burn.sql`
- `BnbBurnService` + `AccountController` GET/POST `/bnbBurn`（含 `/sapi/bnbBurn`）
- `AccountInfoService.commission` 折扣投影
- 限频 weight=1

## 已验证

| 用例 | 结果 |
|------|------|
| `BnbBurnServiceTest` / `AccountInfoServiceTest` / `RateLimitServiceTest` | PASS |
| 冒烟：默认 off → POST on → GET on；commission `BNB/0.25`；缺参 400 | PASS（`M85_SMOKE_PASS=True`） |

## 范围外

- 成交结算改用 BNB 扣费  
- 杠杆利息 BNB 扣息  
- **不**标记 production-ready  
