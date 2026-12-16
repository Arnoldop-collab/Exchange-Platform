# M50 验收记录 — LOCAL 模拟提现

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | 交易所 LOCAL/测试资金出金；**非**主网提现 |
| 服务 | core `:18091` |

## 语义

| 行为 | 说明 |
|------|------|
| 分录 | Dr `USER_AVAILABLE` / Cr `HOT_WALLET_SIM`（充值反向） |
| 余额 | 扣减 `account_balances.available`；不足 → `INSUFFICIENT_BALANCE` |
| 幂等 | `idempotencyKey`；复用返回 `reused=true` |
| 主网 | 仍关闭；响应 `mode=LOCAL_SIM` |

## 已交付

- `LedgerService.simulateWithdraw`
- `POST /api/v1/wallet/withdrawals/simulate` + `/api/v1/withdrawals/simulate`
- 前端模拟提现表单
- 分录平衡单测

## 已验证

| 用例 | 结果 |
|------|------|
| `LedgerPostingValidationTest` | PASS |
| 充 1000 → 提 250 → available=750；别名幂等 reused | PASS |
| 超额提现 → 400 | PASS |
| `npm run build` | PASS |
| 冒烟汇总 | PASS（`M50_SMOKE_PASS=True`） |

## 范围外

- 链上签名、审核流、手续费档、地址白名单  
- **不**标记 production-ready  
