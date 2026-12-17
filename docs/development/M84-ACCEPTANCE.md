# M84 验收记录 — Funding walletType 提现申请

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v1/capital/withdraw/apply` `walletType=0|1` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| walletType=0 | 从 SPOT 扣款 |
| walletType=1 | 从 FUNDING 扣款（懒创建 FUNDING 账户） |
| 白名单 | 始终绑定用户 SPOT 白名单 |
| 历史 | SPOT+FUNDING 提现一并投影，含 walletType |
| 主网 | 仍关闭 |

## 已交付

- `LedgerService.simulateWithdraw` 支持 SPOT/FUNDING
- `WithdrawApplyService` Funding 路径
- withdraw history 用户级账户聚合

## 已验证

| 用例 | 结果 |
|------|------|
| `WithdrawApplyServiceTest` | PASS |
| walletType=1：Funding 17→12；history `walletType=1`；幂等；SPOT apply 仍可用 | PASS |

## 范围外

- 主网提现 / Travel Rule  
- 合约模拟  
- **不**标记 production-ready  
