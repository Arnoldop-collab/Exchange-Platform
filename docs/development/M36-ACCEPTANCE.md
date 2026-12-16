# M36 验收记录 — ping / time / @aggTrade

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/ping`、`GET /api/v3/time`、`<symbol>@aggTrade` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 接口 | 行为 |
|------|------|
| `GET /ping` | 返回空对象（连通性） |
| `GET /time` | `{ serverTime }` epoch ms |
| WS `btcusdt@aggTrade` | 成交后推送 `e=aggTrade`，字段 a/p/q/f/l/T/m |

LOCAL：每条 tape 打印映射为一条 aggTrade（f=l=tape PK），直至撮合侧原生归集。

## 已交付

- `ConnectivityController`
- `MarketDataService.broadcastAggTrade`
- 修复行情 WS 订阅 ACK：`Map.of(null)` NPE → 连接 1011 断开
- 前端订阅 `@aggTrade` + `ping`/`serverTime` + 顶栏 Srv 时

## 已验证

| 用例 | 结果 |
|------|------|
| 实机 ping / time | PASS（`PING_TIME_PASS=True`） |
| 实机 WS 订阅 ACK | PASS（`{"result":null,"id":7}`） |
| 实机成交触发 aggTrade WS | PASS（`AGG_WS_PASS=True`） |
| `MarketWsAckTest` | PASS |
| `npm run build` | PASS |

## 范围外

- 撮合引擎原生多笔归集 ID、加权时钟偏移告警  
- **不**标记 production-ready  
