# M88 验收记录 — Spot VIP 费率 + 复牌

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot VIP 费率投影（公开档位近似）；`account/commission` / `asset/tradeFee`；下架后复牌 ops |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| VIP 0–9 | LOCAL 折扣 0%/5%/…/50% 作用于 symbol base bps |
| commission / tradeFee / account | 按账户 `vip_level` 投影有效费率 |
| BNB Burn | 仍叠加 discount 字段（结算资产不变） |
| relist | `symbols.status=TRADING`；不删除下架历史 |

## 已交付

- `VipFeeService` + `POST /ops/account/vipLevel`
- `AccountInfoService` / `AssetWalletService` VIP 费率
- `DelistScheduleService.relist` + `POST /ops/spot/relist`

## 已验证

| 用例 | 结果 |
|------|------|
| `VipFeeServiceTest` / `AssetWalletServiceTest` | PASS |
| 冒烟：VIP5 → maker `0.0008`；ETHUSDT relist 后非 `SYMBOL_HALTED` | PASS（`M88_SMOKE_PASS=True`） |

## 范围外

- 真实成交结算改费率协议  
- 声称币安内部 VIP 表  
- **不**标记 production-ready  
