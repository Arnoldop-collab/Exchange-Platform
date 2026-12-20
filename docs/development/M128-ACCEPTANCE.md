# M128 验收记录 — Spot 虚拟子账户充值地址/历史

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `POST /sapi/v1/sub-account/virtualSubAccount`；`GET /sapi/v1/capital/deposit/subAddress` / `subHisrec` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| virtualSubAccount | `subAccountString`→`{str}_virtual@local-sub.invalid`；幂等回放 |
| subAddress | master 查子账户 LOCAL 充值地址（同源 deposit/address） |
| subHisrec | 子账户充值历史；status 限 0/1/6 |
| ops deposit | LOCAL 向子账户 `simulateDeposit` 供冒烟 |
| 登录 | 虚拟子账号 password 禁用，不可登录 |

## 已交付

- Flyway `V64__sub_accounts.sql`
- `SubAccountService` + `SubAccountController` + RateLimit
- `SubAccountServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `SubAccountServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：create → subAddress → ops deposit → subHisrec | PASS（`M128_SMOKE_PASS=True`） |

## 范围外

- 子账户列表/划转/合约/杠杆全量 API  
- 合约模拟（继续延后至 M130+）  
- **不**标记 production-ready  
