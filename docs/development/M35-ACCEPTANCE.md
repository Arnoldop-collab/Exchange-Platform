# M35 验收记录 — openOrders 按 type 过滤

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot openOrders 扩展：可选 `type`（LOCAL；官方仅 symbol/side 子集） |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

| 接口 | 参数 | 行为 |
|------|------|------|
| `GET /api/v1/openOrders` | `symbol?`、`side?`、`type?` | 列出未完成委托；`type` 为 OMS ord_type |
| `DELETE /api/v1/openOrders` | `symbol?`、`side?`、`type?` | 仅撤销匹配类型的挂单 |

- 非法 `type` → `INVALID_TYPE`（不撤单）
- 可与 `side` / `symbol` 组合

## 已交付

- `OpenOrderType` 规范化 + 单测
- OMS `listOpen` / `cancelOpenOrders` 动态过滤
- 前端 Cancel LIMIT

## 已验证

| 用例 | 结果 |
|------|------|
| `OpenOrderTypeTest` | PASS |
| 实机 GET/DELETE `type` + 非法 type | PASS（`OPEN_TYPE_PASS=True`：LIMIT vs LIMIT_MAKER） |
| `npm run build` | PASS |

## 范围外

- MAX_NUM_ICEBERG_ORDERS、跨账户运营撤单  
- **不**标记 production-ready  
