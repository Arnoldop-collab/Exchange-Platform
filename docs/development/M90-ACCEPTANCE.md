# M90 验收记录 — Spot 账户状态 + 提现取消

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/account/status`；`POST /sapi/v1/capital/withdraw/cancel` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| account/status | `{data:"Normal"}`；API 交易锁或账户非 ACTIVE → `Lock` |
| apply pendingTopUp | status=7 Pending Top-Up（资金已扣，可取消） |
| apply 默认 | status=6 Completed（兼容既有） |
| cancel | 仅 status=7；冲正入账 DEPOSIT_SIM；status→1 |
| history | 投影 status；支持 `idList`（最多 45） |

## 已交付

- Flyway `V43__capital_withdraw_status.sql`
- `AccountStatusService` / `WithdrawApplyService.cancel`
- history `idList` + status 过滤

## 已验证

| 用例 | 结果 |
|------|------|
| `AccountStatusServiceTest` / `WithdrawCancelServiceTest` / `CapitalHistoryServiceTest` | PASS |
| 冒烟：Normal；pending apply→cancel→余额回补；idList | PASS（`M90_SMOKE_PASS=True`） |

## 范围外

- 主网热钱包顶仓状态机  
- Travel Rule  
- **不**标记 production-ready  
