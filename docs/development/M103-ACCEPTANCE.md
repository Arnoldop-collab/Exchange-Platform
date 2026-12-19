# M103 验收记录 — Spot 网络 busy / 启停闸门

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `depositEnable` / `withdrawEnable` / `busy` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| depositEnable | false → 充值/credit → `DEPOSIT_DISABLED` |
| withdrawEnable | false → 提现 simulate/apply → `WITHDRAW_DISABLED` |
| busy | true → 充提均拒 → `NETWORK_BUSY` |
| getall | networkList 投影；coin 级 `depositAllEnable`/`withdrawAllEnable` 跟随 LOCAL 网络 |
| LOCAL ops | `POST /ops/capital/network/flags` 更新标志 |

## 已交付

- Flyway `V52__capital_network_enable_busy.sql`
- `CapitalConfigService.assertDepositAllowed` / `assertWithdrawAllowed` / `updateNetworkFlags`
- Wallet / Withdraw / credit-apply 接线

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` | PASS |
| 冒烟：busy 拒充值；withdrawEnable=false 拒提现 | PASS（`M103_SMOKE_PASS=True`） |

## 范围外

- 多链网络矩阵  
- 主网签名（仍默认关闭）  
- **不**标记 production-ready  
