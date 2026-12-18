# M94 验收记录 — Spot 充值一键上账

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v1/capital/deposit/credit-apply` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| arrival seed | status 7 Wrong / 8 Waiting confirm（无链上监控） |
| credit-apply | `depositId` 优先，否则 `txId`；`DEPOSIT_SIM` 入账 → status 1 |
| 响应 | `{code:"000000", message:"success", data:true, success:true}` |
| hisrec | 合并 arrival + 普通模拟充值；已上账 arrival 不重复投影 ledger |

## 已交付

- Flyway `V46__capital_deposit_credit_apply.sql`
- `DepositCreditApplyService` + CapitalController + hisrec 合并

## 已验证

| 用例 | 结果 |
|------|------|
| `DepositCreditApplyServiceTest` / `CapitalHistoryServiceTest` / RateLimit | PASS |
| 冒烟：seed status8 → hisrec → credit-apply → status1 + 余额 | PASS（`M94_SMOKE_PASS=True`） |

## 范围外

- 真实链上过期地址监听  
- 子账户 Cloud subAccountId  
- **不**标记 production-ready  
