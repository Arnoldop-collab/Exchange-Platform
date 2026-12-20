# M115 验收记录 — Spot networkList specialTips

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/capital/config/getall` → `specialTips` / `specialWithdrawTips`；2024-04-08 删除 `resetAddressStatus` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 配置 | `capital_network_limits.special_tips` / `special_withdraw_tips` |
| getall | networkList 投影上述字段 |
| 对齐 | **不再**投影 `resetAddressStatus`（币安已删） |
| ops | `POST /ops/capital/network/tips`（null 保留；空串清空） |

## 已交付

- Flyway `V59__capital_network_special_tips.sql`
- `CapitalConfigService.updateNetworkTips` + localNetwork 投影
- CapitalController ops 端点

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` | PASS |
| 冒烟：USDT tips 种子；无 resetAddressStatus；ops 更新 | PASS（`M115_SMOKE_PASS=True`） |

## 范围外

- 多语言 tips / CMS  
- **不**标记 production-ready  
