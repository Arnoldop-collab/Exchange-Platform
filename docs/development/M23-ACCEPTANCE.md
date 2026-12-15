# M23 验收记录 — GTX / LIMIT_MAKER（Post-Only）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `timeInForce=GTX` / `type=LIMIT_MAKER` |
| 服务 | matching `:18092`、core `:18091`、web `:5173` |

## 语义

- Post-only：若挂单会立即吃单（taker），整单 `EXPIRED`，不成交、不入簿
- 不会吃单时按 maker 挂簿（`NEW`）
- `LIMIT_MAKER` 在 OMS 强制映射为 `tif=GTX`
- LIMIT 亦可显式选择 `GTX`

## 已交付

- matching `TimeInForce.GTX` + `SymbolMatcher` 门禁
- OMS 支持 `LIMIT_MAKER` / `GTX`
- 前端类型 `LIMIT_MAKER` + TIF `GTX`
- 单测：`TimeInForceMatchingTest`（GTX）、`LimitMakerTifGuardTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `TimeInForceMatchingTest`（含 GTX） | PASS |
| `LimitMakerTifGuardTest` | PASS |
| `npm run build` | PASS |
| 实机 LIMIT_MAKER 穿价 → EXPIRED；低于卖一 → NEW | PASS |

## 范围外

- 冰山、GTD  
- **不**标记 production-ready  
