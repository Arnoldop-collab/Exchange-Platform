# M80 验收记录 — Spot Convert getQuote / acceptQuote

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST /sapi/v1/convert/getQuote`、`acceptQuote`、`GET orderStatus` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 汇率 | BTC 枢轴 LOCAL 模拟（dust_asset_rates + BNB=0.002）；非实时行情 |
| 报价 | `validTime` 默认 10s；过期拒绝 accept |
| 成交 | 复式跨资产：Dr/Cr HOT 两侧；幂等 `convert:{quoteId}` |
| walletType | 仅 `SPOT` |

## 已交付

- Flyway `V37__convert_quotes.sql`
- `LedgerService.convertSpot`
- `ConvertService` + `ConvertController`

## 已验证

| 用例 | 结果 |
|------|------|
| `ConvertServiceTest` | PASS |
| `getQuote` USDT→BNB ratio=0.005；`acceptQuote` SUCCESS；幂等 | PASS |
| `orderStatus`；`walletType=FUNDING` 拒绝 | PASS |

## 范围外

- FUNDING/EARN 钱包兑换  
- 实时做市报价  
- exchangeInfo / tradeFlow → **M81**  
- 合约模拟  
- **不**标记 production-ready  
