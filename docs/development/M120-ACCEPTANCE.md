# M120 验收记录 — Spot getall depositDesc/withdrawDesc

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/capital/config/getall` → `networkList.depositDesc` / `withdrawDesc` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| Enable=true | 对应 Desc 为空串（不再把主网政策写入 withdrawDesc） |
| depositEnable=false | `depositDesc`=`Deposit suspended`；busy 且禁用 → `Network busy` |
| withdrawEnable=false | `withdrawDesc`=`Withdraw suspended`；busy 且禁用 → `Network busy` |
| specialWithdrawTips | 主网禁用说明仍投影于此 |

## 已交付

- `CapitalConfigService.localNetwork` 条件投影 + `depositDesc`/`withdrawDesc` 助手
- 单测：启用为空；禁用有文案

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` | PASS |
| 冒烟：启停后 getall Desc | PASS（`M120_SMOKE_PASS=True`） |

## 范围外

- 合约模拟（继续延后至 M121+）
- **不**标记 production-ready
