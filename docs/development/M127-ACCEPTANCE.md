# M127 验收记录 — Spot custody transfer-history

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `GET /sapi/v1/asset/custody/transfer-history` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| email | 必填；按 master 下委托方邮箱过滤（大小写不敏感） |
| 时间窗 | startTime/endTime 必填；≤ 90 天 |
| type | 可选 `Delegate` / `Undelegate` |
| 分页 | current/size（默认 1/10，size≤100） |
| ops seed | Delegate→withdraw_sim；Undelegate→deposit_sim；`clientTranId` 幂等 |

## 已交付

- Flyway `V63__asset_custody_transfer_history.sql`
- `CustodyTransferService` + Controller + RateLimit（LOCAL cap 40）
- `CustodyTransferServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `CustodyTransferServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：ops Delegate → history 命中 + 幂等回放 | PASS（`M127_SMOKE_PASS=True`） |

## 范围外

- 真实托管域 / 主网委托  
- 子账户体系（virtualSubAccount 等）  
- 合约模拟（继续延后至 M128+）  
- **不**标记 production-ready  
