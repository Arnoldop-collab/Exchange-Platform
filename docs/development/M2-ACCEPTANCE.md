# M2 验收记录 — 资产与复式账本

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-14 |
| 服务 | exchange-core `:18091` |

## 已验证

| 用例 | 结果 |
|------|------|
| Flyway `V2__asset_ledger.sql` | PASS |
| 单元测试 Money / 借贷平衡检测（4） | PASS |
| 模拟充值复式入账 | PASS |
| 充值幂等（同 idempotencyKey） | PASS |
| 余额冻结 reserve | PASS |
| 买单结算 settle + `balanced=true` | PASS |
| 成交结算幂等 `settle:trade:{tradeId}` | PASS |
| 解冻 release 剩余冻结 | PASS |

## 资金轨迹样例

1. 充值 `10000 USDT` → available=10000  
2. 冻结 `1000 USDT` → available=9000 / frozen=1000  
3. 结算买入 `0.01 BTC`，扣 `500+1` USDT → BTC available=0.01，USDT frozen=499  
4. 解冻剩余 → USDT available=9499 / frozen=0  

## 不变量

- 成功账务借贷平衡  
- 重复结算不二次扣款  
- 余额投影不为负  
- Redis 未参与资金权威  

## 后续

M3 OMS 将调用 `reserve/release`；M5 Clearing 扩展完整买卖双方结算分录。
