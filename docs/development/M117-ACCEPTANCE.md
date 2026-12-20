# M117 验收记录 — Spot getall `trading` 真实投影

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-20 |
| 对标 | Binance `GET /sapi/v1/capital/config/getall` → 币种行 `trading` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| trading=true | 资产作为 base 或 quote 出现在至少一条 `symbols.status=TRADING` 交易对 |
| trading=false | ENABLED 资产但无 TRADING 市场（如下架后仅 BREAK） |
| 同源 | 单次 DISTINCT UNION 查询，与 getall 同请求投影 |

## 已交付

- `CapitalConfigService.tradingAssetCodes()` + getall `trading` 投影
- 单测：`configGetAllProjectsTradingFromTradableSymbols`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` | PASS |
| 冒烟：BTCUSDT 下架后 BTC `trading=false`；relist 后恢复 | PASS（`M117_SMOKE_PASS=True`） |

## 范围外

- Spot asset tags 端点仍固定 `trading=true`（对标公开行为）
- 合约模拟（继续延后至 M118+）
- **不**标记 production-ready
