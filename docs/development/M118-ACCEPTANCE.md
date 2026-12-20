# M118 验收记录 — Spot assetDetail 充提状态对齐

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/asset/assetDetail` → `depositStatus` / `withdrawStatus` / `depositTip` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| depositStatus | LOCAL 网络 `depositEnable && !busy`（单网络即「全部网络」） |
| withdrawStatus | LOCAL 网络 `withdrawEnable && !busy`（不再恒 false） |
| depositTip | 仅当 depositStatus=false：优先 specialTips，否则 busy→`Network busy`，否则 `Deposit suspended` |
| 同源 | minWithdrawAmount / withdrawFee 仍来自 `capital_network_limits` |

## 已交付

- `AssetWalletService.assetDetail` 投影改读 `CapitalConfigService.networkLimits`
- 单测：启停/busy/tip 省略

## 已验证

| 用例 | 结果 |
|------|------|
| `AssetWalletServiceTest` | PASS |
| 冒烟：flags 关闭充值后 tip；busy 双关 | PASS（`M118_SMOKE_PASS=True`） |

## 范围外

- 多网络 ALL 聚合（LOCAL 仅 LOCAL）
- 合约模拟（继续延后至 M119+）
- **不**标记 production-ready
