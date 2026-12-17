# M77 验收记录 — getUserAsset + deposit address/list

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v3/asset/getUserAsset`、`GET /sapi/v1/capital/deposit/address/list` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| getUserAsset | 默认省略零余额；可选 `asset` 过滤；`needBtcValuation=true` 附加 LOCAL BTC 估值 |
| 估值 | BTC=1；dust_asset_rates；BNB=`0.002`（LOCAL 模拟，非行情） |
| address/list | 列出已落库 LOCAL 充值地址；`ensure=true` 时为启用资产补齐地址 |
| 主网 | 充提主网仍关闭 |

## 已交付

- `AssetWalletService.getUserAsset`
- `CapitalConfigService.depositAddressList`
- Controller + 限频权重

## 已验证

| 用例 | 结果 |
|------|------|
| `AssetWalletServiceTest` / `CapitalConfigServiceAddressListTest` | PASS |
| `POST /asset/getUserAsset?needBtcValuation=true` → BNB/USDT + btcValuation | PASS |
| `GET /capital/deposit/address/list?ensure=true` → 4 LOCAL 地址；`coin=BTC` 过滤 | PASS |

## 范围外

- 万能划转（MAIN↔UMFUTURE 等）→ Funding 见 **M78**；合约仍延后  

- 实时 BTC 行情估值  
- **不**标记 production-ready  
