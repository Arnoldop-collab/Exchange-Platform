# M86 验收记录 — Spot 提现额度 / 账户信息 / 钱包余额

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/capital/withdraw/quota`、`GET /sapi/v1/account/info`、`GET /sapi/v1/asset/wallet/balance` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| withdraw/quota | `wdQuota` / `usedWdQuota`（USD，LOCAL 固定参考汇率） |
| apply 闸门 | 超额 → `WITHDRAW_QUOTA_EXCEEDED`（幂等复用跳过） |
| account/info | `vipLevel`；margin/futures/options/PM = false |
| wallet/balance | Spot + Funding；`balance` 为 BTC/USDT 计价名义 |

## 已交付

- Flyway `V41__account_withdraw_quota_info.sql`
- `WithdrawQuotaService` + apply 闸门
- `AccountSapiInfoService` / `WalletBalanceService`
- 限频权重对齐公开文档（LOCAL cap）

## 已验证

| 用例 | 结果 |
|------|------|
| `WithdrawQuotaServiceTest` / `AccountSapiInfoServiceTest` / `WithdrawApplyServiceTest` / `RateLimitServiceTest` | PASS |
| 冒烟：info/quota/wallet/balance；apply 后 usedWdQuota=50 | PASS（`M86_SMOKE_PASS=True`） |

## 范围外

- 实时汇率 / VIP 动态额度  
- 主网提现  
- **不**标记 production-ready  
