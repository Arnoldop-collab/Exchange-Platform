# M92 验收记录 — Spot Fast Withdraw Switch

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v1/account/enableFastWithdrawSwitch` / `disableFastWithdrawSwitch` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 默认 | `fast_withdraw_enabled=false` |
| enable / disable | 持久化 SPOT 账户偏好；**不**开启主网托管 |
| apply | 开启时落库 `fast_withdraw=true`；响应 `transferType=1` |
| history | Fast 行：`transferType=1`，`info=FAST_WITHDRAW`，`transactionFee=0` |

## 已交付

- Flyway `V44__account_fast_withdraw_switch.sql`
- `FastWithdrawSwitchService` + AccountController enable/disable + ops status
- `WithdrawApplyService` / `CapitalHistoryService` 投影

## 已验证

| 用例 | 结果 |
|------|------|
| `FastWithdrawSwitchServiceTest` / `WithdrawApplyServiceTest` / RateLimit | PASS |
| 冒烟：off→enable→apply transferType1→disable | PASS（`M92_SMOKE_PASS=True`） |

## 范围外

- 真实站内即时划转结算协议  
- 主网提现  
- **不**标记 production-ready  
