# M97 验收记录 — Spot 充值粉尘门槛

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `depositDust`（低于门槛不上账） |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| depositDust | 来自 `capital_network_limits`（如 USDT=`0.01`） |
| simulate deposit | amount &lt; dust → `DEPOSIT_DUST` |
| arrival seed / credit-apply | 同样闸门 |
| 豁免 | 提现冲正、Cloud-Mining refund 等内部复式路径 |

## 已交付

- `CapitalConfigService.assertAboveDepositDust`
- `WalletController` / `DepositCreditApplyService` 接线

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / `DepositCreditApplyServiceTest` | PASS（`mvn -Dtest=CapitalConfigServiceTest,DepositCreditApplyServiceTest test`） |
| 冒烟：低于 dust 拒；等于/高于可入账 | PASS（`M97_SMOKE_PASS=True`；拒码 `DEPOSIT_DUST`） |

## 范围外

- 链上粉尘自动丢弃协议  
- **不**标记 production-ready  
