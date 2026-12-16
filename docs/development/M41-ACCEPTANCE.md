# M41 验收记录 — GET /account

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/account` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 字段 | 行为 |
|------|------|
| `balances[].asset/free/locked` | 来自账本投影 available/frozen |
| `omitZeroBalances=true` | 跳过 free=locked=0 |
| `commissionRates` | 取首个 TRADING 交易对 fee bps → 小数费率 |
| `canWithdraw` | LOCAL 固定 `false`（主网提现默认关闭） |
| `permissions` | `["SPOT"]` |

## 已交付

- `AccountInfoService` / `AccountController`
- 前端 `exchangeApi.account`
- bps→费率单测

## 已验证

| 用例 | 结果 |
|------|------|
| `AccountInfoServiceTest` | PASS |
| 实机 /account + omitZeroBalances | PASS（`ACCOUNT_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- 按 UID 等级差异化佣金、提现审批流  
- **不**标记 production-ready  
