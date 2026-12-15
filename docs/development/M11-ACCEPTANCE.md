# M11 验收记录 — MARKET + K 线行情 UI

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot MARKET（base qty）+ 公开 klines/ticker/depth |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 已交付

### 撮合 / OMS
| 能力 | 说明 |
|------|------|
| `placeMarket` | 吃对手盘任意价；不挂簿；剩余 `expired` |
| Journal `PLACE_MARKET` | 可重放 |
| OMS `type=MARKET` | 强制 IOC 语义；BUY 按盘口估名义+滑点缓冲冻结 |
| 过滤器 | LOT_SIZE + MIN_NOTIONAL（参考价）；无 PRICE_FILTER |

### 行情 / 前端
| 能力 | 说明 |
|------|------|
| `GET /api/v1/klines` | 既有 M6 投影，前端接入 |
| K 线组件 | `lightweight-charts` 蜡烛图（1m LOCAL） |
| Ticker 条 | last / 24h% / vol / source |
| 下单 | LIMIT（GTC/IOC/FOK）+ MARKET |
| WS | 成交后刷新 klines 缓存 |

## 已验证

| 用例 | 结果 |
|------|------|
| `MarketMatchingTest` | PASS |
| TIF / Journal / OrderBook 回归 | PASS |
| OMS 过滤器单测（先校验后规范化） | PASS |
| `npm run build` | PASS |
| 实机 MARKET → `FILLED` | PASS |
| 实机 `GET /klines?interval=1m` 有数据 | PASS |
| 实机 ticker source=LOCAL | PASS |

## 范围外

- `quoteOrderQty` 市价买、多周期 K 线切换、深度图  
- MFA、限频  
- **不**标记 production-ready  
