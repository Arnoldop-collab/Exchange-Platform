# M83 验收记录 — Spot capital/withdraw/apply（LOCAL）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v1/capital/withdraw/apply` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 网络 | 仅 `LOCAL`；主网签名/广播**永不**启用 |
| 白名单 | 必须已配置且地址命中 `whiteStatus=true` |
| walletType | 仅 `0`（SPOT） |
| 幂等 | `withdrawOrderId` → 复用同一 `id` |
| 响应 | `{id}` = ledger tx UUID 去横线 |
| 历史 | withdraw/history 投影真实申请地址 |

## 已交付

- Flyway `V39__capital_withdraw_apply.sql`
- `WithdrawApplyService` + controller
- history LEFT JOIN 地址

## 已验证

| 用例 | 结果 |
|------|------|
| `WithdrawApplyServiceTest` | PASS |
| 非 LOCAL / walletType=1 拒绝 | PASS |
| apply 返回 `id`；幂等 `reused`；history 地址=白名单 | PASS |

## 范围外

- 主网提现 / Travel Rule  
- Funding walletType=1 → **M84**  

- 合约模拟  
- **不**标记 production-ready  
