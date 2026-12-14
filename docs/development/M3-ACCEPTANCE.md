# M3 验收记录 — OMS 订单管理

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-14 |
| 服务 | exchange-core `:18091` |

## 已验证

| 用例 | 结果 |
|------|------|
| Flyway `V3__orders_oms.sql`（BTCUSDT/ETHUSDT） | PASS |
| 状态机单元测试 | PASS |
| `GET /api/v1/markets` | PASS |
| LIMIT GTC 买单下单 → `NEW` + 冻结 quote | PASS |
| `clientOrderId` 幂等返回同一订单 | PASS |
| 撤单 → `CANCELED` + 解冻余额 | PASS |
| 重复撤单幂等 | PASS |
| 当前委托列表 | PASS |

## 资金轨迹样例

1. 充值 10000 USDT  
2. 买入 LIMIT `BTCUSDT 50000 x 0.01` → available=9500 / frozen=500  
3. 撤单 → available=10000 / frozen=0  

## M3 范围说明

- 已接入 `ledger.reserve/release`  
- 尚未接入撮合引擎（订单停留 NEW，等待 M4）  
- 暂仅支持 LIMIT + GTC  
