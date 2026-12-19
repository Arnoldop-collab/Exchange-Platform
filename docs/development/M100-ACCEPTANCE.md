# M100 验收记录 — Spot dust accountType

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance Spot dust / dust-btc / dribblet `accountType` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 缺省 / SPOT / MAIN | 使用 SPOT 钱包余额 |
| FUNDING | 使用 FUNDING 钱包余额（LOCAL） |
| MARGIN | `UNSUPPORTED_ACCOUNT_TYPE`（延后） |
| 账本 | `dustConvert` 允许 SPOT 或 FUNDING |
| 响应 | 回显 `accountType` |

## 已交付

- `DustService.normalizeAccountType` + 重载 dustBtc/dustTransfer/dribblet
- `AssetWalletController` 按钱包解析账户
- `LedgerService.dustConvert` → `assertAccountLocalSpotOrFunding`

## 已验证

| 用例 | 结果 |
|------|------|
| `DustServiceTest` | PASS |
| 冒烟：SPOT/FUNDING 预览；MARGIN 拒；FUNDING dust→dribblet | PASS（`M100_SMOKE_PASS=True`） |

## 范围外

- Margin 账户 dust  
- **不**标记 production-ready  
