# M22 验收记录 — 增量 depthUpdate

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot Diff. Depth Stream（`depthUpdate`） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

- WS 流：`btcusdt@depthUpdate` → `{ e, E, s, U, u, b, a }`
- `b`/`a` 为变更档；数量 `0` 表示删除该价位
- 仍推送 `btcusdt@depth` 全量快照（兼容 / 断序重同步）
- 挂单/撤单触发 `BookChangedEvent`；成交路径经 outbox 推送
- 前端：`applyDepthUpdate`；序列缺口时 invalidate REST `/depth`

## 已交付

- `DepthDiffService` + 单测
- `MarketDataService.publishDepth` / `BookChangedEvent`
- `useMarketWs` 订阅 `depthUpdate`

## 已验证

| 用例 | 结果 |
|------|------|
| `DepthDiffServiceTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| `npm run build` | PASS |

## 范围外

- 100ms/1000ms 推送节流档、按 tick 聚合  
- 撮合侧 per-order journal 差分（当前为 top-N 快照 diff）  
- **不**标记 production-ready  
