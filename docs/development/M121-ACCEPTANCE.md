# M121 验收记录 — Spot accountSnapshot totalAssetOfBtc

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/accountSnapshot` → `data.totalAssetOfBtc` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| totalAssetOfBtc | Σ (free+locked) × LOCAL `to_btc_rate`（与 getUserAsset 同源） |
| 无汇率资产 | 贡献 0 |
| 历史快照 | 仍仅返回当前 live 一条（不落库日切） |

## 已交付

- `AssetWalletService.btcValuationRates()` 复用
- `AccountSnapshotService` 投影 totalAssetOfBtc
- `AccountSnapshotServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `AccountSnapshotServiceTest` | PASS |
| 冒烟：模拟充值后 snapshot 估值 | PASS（`M121_SMOKE_PASS=True`） |

## 范围外

- 日切历史快照持久化  
- 合约模拟（继续延后至 M122+）  
- **不**标记 production-ready  
