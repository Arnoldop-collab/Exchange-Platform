# M31 验收记录 — STP EXPIRE_MAKER / EXPIRE_BOTH

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot 公开 `selfTradePreventionMode` 引擎侧模式 |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 模式 | 行为 |
|------|------|
| `NONE` | 允许同账户成交 |
| `EXPIRE_TAKER`（默认） | 触及自有挂单时吃单方过期 |
| `EXPIRE_MAKER` | 撤销会自成交的挂单，吃单继续吃下一档 |
| `EXPIRE_BOTH` | 撤销挂单并过期吃单 |

- 配置：`matching.stp-mode`（默认 `EXPIRE_TAKER`）
- 撮合结果 `expiredMakerOrderIds` → OMS `cancelOneInternal(..., "STP expired maker")`
- LOCAL 本里程碑为**引擎级**模式；按单字段 `selfTradePreventionMode` 仍为后续项

## 已交付

- `StpMode` 扩展 + `SymbolMatcher` 分支
- `MatchResult.expiredMakerOrderIds` + OMS 回写
- 单测：`SelfTradePreventionTest`（三种模式）

## 已验证

| 用例 | 结果 |
|------|------|
| `SelfTradePreventionTest` | PASS |
| matching 回归（OrderBook/TIF/MARKET/quote） | PASS |

## 范围外

- 下单请求级 STP 字段、EXPIRE_MAKER 多档级联压测  
- **不**标记 production-ready  
