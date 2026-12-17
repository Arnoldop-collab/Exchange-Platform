# M72 验收记录 — Spot apiTradingStatus / apiRestrictions

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `GET /sapi/v1/account/apiTradingStatus`、`GET /sapi/v1/account/apiRestrictions` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| apiTradingStatus | `isLocked` / `plannedRecoverTime` / `triggerCondition` / `indicators` / `updateTime` |
| 下单 | 锁定账户 → `API_TRADE_LOCKED`（place / test / SOR） |
| apiRestrictions | JWT 默认可现货交易；API Key 反映 READ/TRADE；`enableWithdrawals/Futures=false` |
| LOCAL | `POST /account/apiTradingStatus` 设置锁 |

## 已交付

- Flyway `V31__account_api_trading_status.sql`
- `ApiTradingStatusService` / `ApiRestrictionsService`
- `AccountController` 查询 + LOCAL 锁
- `OrderService` 下单前强制校验

## 已验证

| 用例 | 结果 |
|------|------|
| `ApiTradingStatusServiceTest` / `ApiRestrictionsServiceTest` | PASS |
| 冒烟：锁后 `API_TRADE_LOCKED`、解锁后可下单；restrictions 拒 futures/withdraw | PASS（`M72_SMOKE_PASS=True`） |

## 范围外

- 真实 GCR/IFER/UFR 自动熔断策略  
- sapi 路径独立网关  
- **不**标记 production-ready  
