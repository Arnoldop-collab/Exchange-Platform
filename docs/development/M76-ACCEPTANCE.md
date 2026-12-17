# M76 验收记录 — Spot dust / dribblet 小额资产兑换

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `POST /sapi/v1/asset/dust-btc`、`POST /sapi/v1/asset/dust`、`GET /sapi/v1/asset/dribblet` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 目标资产 | 兑换为 `BNB`（LOCAL 模拟） |
| 费率 | `dribbletPercentage=0.02`；`toBNBOffExchange = toBNB * (1-0.02)` |
| 资格 | `available > 0` 且 `<= max_dust_amount`（`dust_asset_rates`） |
| 账本 | 复式：Dr USER_AVAILABLE(from) / Cr HOT；Dr HOT(BNB) / Cr USER + FEE |
| 幂等 | 可选 `idempotencyKey` → `dust:{accountId}:{key}` |
| 汇率 | **LOCAL 模拟报价**，非实时行情 |

## 已交付

- Flyway `V34__dust_conversions.sql`（BNB 资产、系统账、rates、conversions）
- `LedgerService.dustConvert`
- `DustService` + `AssetWalletController` dust/dust-btc/dribblet

## 已验证

| 用例 | 结果 |
|------|------|
| `DustServiceTest` | PASS |
| `POST /asset/dust-btc` → USDT details，`dribbletPercentage=0.02` | PASS |
| `POST /asset/dust?asset=USDT` → `totalTransfered=0.0147`；幂等 `reused=true` | PASS |
| `GET /asset/dribblet` → `total=1`，BNB 余额 `0.0147`，USDT `0` | PASS |

## 范围外

- 实时市价兑换 / 链上清算  
- Margin 账户 dust  
- 多实例分布式幂等锁  
- **不**标记 production-ready  
