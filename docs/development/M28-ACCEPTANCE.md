# M28 验收记录 — openOrders 按 side 过滤

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET/DELETE /api/v3/openOrders` 可选 `side` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 接口 | 参数 | 行为 |
|------|------|------|
| `GET /api/v1/openOrders` | `symbol?`、`side?` | 列出未完成委托；`side` 为 BUY/SELL |
| `DELETE /api/v1/openOrders` | `symbol?`、`side?` | 仅撤销匹配方向的挂单；对侧保留 |

- 非法 `side` → `INVALID_SIDE`（不撤单）
- OCO：撤一侧腿后复用既有列表收口逻辑

## 已交付

- `OpenOrderSide` 规范化
- OMS `listOpen` / `cancelOpenOrders` 支持 side
- 前端 Cancel buys / Cancel sells / Cancel all
- 单测：`OpenOrderSideTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OpenOrderSideTest` | PASS |
| 实机 GET/DELETE `side` + 非法 side | PASS（`OPEN_SIDE_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- 按 type 过滤、跨账户运营撤单  
- **不**标记 production-ready  
