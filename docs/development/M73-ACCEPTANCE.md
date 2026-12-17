# M73 验收记录 — Spot system/status + capital 充提历史

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `GET /sapi/v1/system/status`、`GET /sapi/v1/capital/deposit/hisrec`、`GET /sapi/v1/capital/withdraw/history` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| system/status | `status=0` normal；`1` maintenance；公开 GET |
| deposit/hisrec | 投影 `DEPOSIT_SIM` 账本；status=1 success；network=LOCAL；≤90 天 |
| withdraw/history | 投影 `WITHDRAW_SIM`；status=6 Completed；withdrawOrderId=idempotencyKey |
| LOCAL | `POST /system/status` 切换维护 |

## 已交付

- `SystemStatusService` / `CapitalHistoryService` / `CapitalController`
- Security 公开 GET system/status

## 已验证

| 用例 | 结果 |
|------|------|
| `SystemStatusServiceTest` / `CapitalHistoryServiceTest` | PASS |
| 冒烟：充/提历史命中；>90 天 `INVALID_TIME_RANGE`；system/status 切换 | PASS（`M73_SMOKE_PASS=True`） |

## 范围外

- 链上 network / address / confirm 真实托管  
- 主网提现签名（默认关闭）  
- **不**标记 production-ready  
