# M71 验收记录 — Spot SOR / usedSor / workingFloor

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `POST /api/v3/sor/order`、`exchangeInfo.sors`、`usedSor`/`workingFloor`、`GET /api/v3/myAllocations` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| exchangeInfo | 按 baseAsset 分组输出 `sors`（LOCAL 可单 symbol） |
| 下单 | `POST /api/v1/sor/order` 仅 LIMIT/MARKET；禁 quoteOrderQty/stop/GTD |
| 投影 | SOR 单：`usedSor=true`，LOCAL 单簿 `workingFloor=EXCHANGE` |
| 分配 | `GET /myAllocations` → 空列表（尚无跨簿 allocation） |

## 已交付

- Flyway `V30__sor_orders.sql`（`used_sor` / `working_floor`）
- `OrderService.placeSor` + `OrderController` / `TradeController.myAllocations`
- `SymbolCatalog.buildSors` / `requireSorEligible`
- `NewOrderRespTypes` / `OrderView` 投影

## 已验证

| 用例 | 结果 |
|------|------|
| `NewOrderRespTypesTest` SOR 字段 / `ExchangeInfoCapabilitiesTest` sors | PASS |
| 冒烟：exchangeInfo.sors；sor/order → usedSor+EXCHANGE；拒非 LIMIT/MARKET；myAllocations 空 | PASS（`M71_SMOKE_PASS=True`） |

## 范围外

- 多稳定币跨簿真实路由与 allocation 落库  
- **不**标记 production-ready  
