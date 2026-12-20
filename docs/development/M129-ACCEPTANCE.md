# M129 验收记录 — Spot 子账户 list / spotSummary

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `GET /sapi/v1/sub-account/list`、`/sub-account/spotSummary` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| list | 可选 email / isFreeze；page 默认 1；limit 默认 1 max 200 |
| list 字段 | email、isFreeze（DISABLED）、createTime、managed 标志恒 false |
| spotSummary | BTC 估值同源 dust 汇率；含 masterAccountTotalAsset |
| spotSummary 分页 | page 默认 1；size 默认 10 max 20 |

## 已交付

- `SubAccountService.list` / `spotSummary`
- Controller + RateLimit 权重 1
- `SubAccountServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `SubAccountServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：create → list → deposit → spotSummary | PASS（`M129_SMOKE_PASS=True`） |

## 范围外

- 子账户划转 / 冻结开关 API  
- 合约模拟（继续延后至 M130+）  
- **不**标记 production-ready  
