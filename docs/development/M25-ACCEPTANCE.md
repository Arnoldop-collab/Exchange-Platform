# M25 验收记录 — MARKET SELL quoteOrderQty

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot MARKET `quoteOrderQty`（BUY 花费 / SELL 收款目标） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

- BUY + `quoteOrderQty`：按报价预算吃 ask，不超支（已有 M12）
- SELL + `quoteOrderQty`：沿 bid 卖出 base，收款不超过目标报价；按价向下取整 base
- 不挂簿；未达目标 → `EXPIRED` + 解冻剩余冻结
- SELL 冻结估算 base（+5% 缓冲），成交后释放剩余

## 已交付

- matching `placeMarketByQuote` 支持 SELL
- OMS 去掉 BUY-only 限制；`estimateBaseFromQuote` 按 side 走 ask/bid
- 前端 MARKET 买卖均可选 by quote
- 单测：`MarketQuoteMatchingTest` SELL 用例

## 已验证

| 用例 | 结果 |
|------|------|
| `MarketQuoteMatchingTest` | PASS |
| `npm run build` | PASS |
| 实机 SELL quoteOrderQty → FILLED，cumQuote≤目标，exec≤orig | PASS |

## 范围外

- 精确「恰好收到 N 报价」含手续费逆向求解  
- **不**标记 production-ready  
