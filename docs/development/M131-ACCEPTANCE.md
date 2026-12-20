# M131 验收记录 — Spot 子账户 status / 冻结

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `GET /sapi/v1/sub-account/status` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| status | 可选 email；投影 isSubUserEnabled / isUserActive / insertTime |
| margin/futures | LOCAL 恒 `false`；mobile=`0` |
| freeze ops | LOCAL `DISABLED`/`ACTIVE`；list `isFreeze` 同源 |
| 闸门 | 冻结后不可 universalTransfer / ops deposit（ACTIVE 过滤） |

## 已交付

- `SubAccountService.status` / `setFreeze`
- Controller + RateLimit（status 权重 10）
- `SubAccountServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `SubAccountServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟 create → status(active) | PASS |
| ops freeze → list isFreeze=true；status disabled | PASS |
| universalTransfer 向冻结子账户 | 404 SUB_ACCOUNT_NOT_FOUND（ACTIVE 闸门） |
| unfreeze → status/list 恢复 ACTIVE | PASS |

## 范围外

- 杠杆/合约 enable API  
- 合约模拟（继续延后至 M132+）  
- **不**标记 production-ready  
