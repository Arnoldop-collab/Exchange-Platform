# M16 验收记录 — 深度图（Depth Chart）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot 交易页累计深度图 + 订单簿量能条 |
| 服务 | core `:18091`、web `:5173` |

## 已交付

| 能力 | 说明 |
|------|------|
| `DepthChart` | SVG 累计买卖盘：买绿 / 卖红，X=价、Y=累计量 |
| 订单簿量能条 | 档位相对最大量宽度条 |
| WS `symbol@depth` | 成交后广播 depth 快照；前端 `setQueryData` |
| REST | 既有 `GET /api/v1/depth`（前端拉 40 档） |

## 已验证

| 用例 | 结果 |
|------|------|
| `npm run build` | PASS |
| `DepthCumulativeTest` / `KlineIntervalTest` | PASS |
| 实机 `GET /depth?symbol=BTCUSDT&limit=40` source=LOCAL | PASS |

## 范围外

- 增量 depthUpdate 差分协议、多档聚合 tickSize  
- **不**标记 production-ready  
