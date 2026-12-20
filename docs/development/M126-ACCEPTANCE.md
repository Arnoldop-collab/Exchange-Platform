# M126 验收记录 — Spot convertible-coins

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `GET/POST /sapi/v1/capital/contract/convertible-coins` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| GET | 返回 `convertEnabled`、已开启 `coins`、`exchangeRates`（USDC/TUSD/USDP=1） |
| POST | `coin`∈USDC\|TUSD\|USDP；`enable` 开关偏好行 |
| 范围 | 仅偏好存储；不移动余额、无主网托管 |

## 已交付

- Flyway `V62__capital_convertible_coins.sql`
- `ConvertibleCoinsService` + CapitalController + RateLimit（LOCAL cap 40）
- `ConvertibleCoinsServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `ConvertibleCoinsServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：enable USDC → GET 含币 → disable | PASS（`M126_SMOKE_PASS=True`） |

## 范围外

- 充提到账时真实自动兑换链路  
- 合约模拟（继续延后至 M128+）  
- **不**标记 production-ready  
