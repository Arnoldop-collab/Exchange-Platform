# M112 验收记录 — Spot withdrawing 投影

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` / `asset/getUserAsset` 字段 `withdrawing` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 定义 | 用户 SPOT+FUNDING（同 user、LOCAL ACTIVE）下 `capital_withdraw_applies.status=7` 金额按币种求和 |
| getall | 币种行 `withdrawing` 投影该汇总（无 pending → `"0"`） |
| getUserAsset | 同口径；仅 withdrawing>0 且 free/locked=0 时仍返回该资产行 |
| 权威 | 账本可用余额仍以 ledger 为准；withdrawing 为 pending 出金投影，非第二本账 |

## 已交付

- `CapitalConfigService.pendingWithdrawingByCoin` + `configGetAll` 投影
- `AssetWalletService.getUserAsset` 同源投影
- 单测：`configGetAllProjectsPendingWithdrawing` / `getUserAssetProjectsPendingWithdrawing`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` + `AssetWalletServiceTest` | PASS |
| 冒烟：pending apply 12.5 → getall/getUserAsset `withdrawing=12.5` | PASS（`M112_SMOKE_PASS=True`） |

## 范围外

- 主网 custody / Travel Rule 在途资金  
- **不**标记 production-ready  
