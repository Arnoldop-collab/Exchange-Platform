# M13 验收记录 — 用户私有数据流（listenKey）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `userDataStream` + 私有 WS 事件子集 |
| 服务 | core `:18091`、web `:5173` |

## 语义

| 能力 | 行为 |
|------|------|
| `POST /api/v1/userDataStream` | 签发 listenKey（JWT/API Key）；TTL 60m（进程内存） |
| `PUT` / `DELETE` | keepalive / close |
| `WS /ws/v1/userData?listenKey=` | 鉴权后推送私有事件 |
| `executionReport` | 下单 NEW、成交 TRADE、撤单 CANCELED、过期 EXPIRED |
| `outboundAccountPosition` | 余额可用/冻结快照 |

## 已交付

- `UserDataStreamService` / `UserDataWsHub` / `UserDataPublisher`
- OMS / Clearing 成交路径 best-effort 推送（失败不影响账务）
- 前端 `useUserDataWs`：登录后自动 listenKey + 失效 openOrders/balances

## 已验证

| 用例 | 结果 |
|------|------|
| `UserDataStreamServiceTest` | PASS |
| `OrderServiceFilterGuardTest` | PASS |
| `npm run build` | PASS |
| 实机 listenKeyAccepted | PASS |
| 实机成交推送 `executionReport` + `outboundAccountPosition` | PASS |

## 范围外

- listenKey 持久化 / 多实例共享  
- 全量 Binance 私有事件字段  
- MFA  
- **不**标记 production-ready  
