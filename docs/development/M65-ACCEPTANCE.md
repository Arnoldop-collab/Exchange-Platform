# M65 验收记录 — Spot myPreventedMatches

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `GET /api/v3/myPreventedMatches` |
| 服务 | matching `:18092`、core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 触发 | STP `EXPIRE_TAKER` / `EXPIRE_MAKER` / `EXPIRE_BOTH` |
| 撮合 | `MatchResult.preventedMatches[]` |
| 落库 | `prevented_matches`（Flyway V26） |
| 查询 | `GET /api/v1/myPreventedMatches`（symbol / fromId / 时间窗） |

## 已交付

- 撮合 `PreventedMatch` + SymbolMatcher 接线
- OMS 持久化 + `PreventedMatchService` 查询
- 单测 STP 含 preventedMatches

## 已验证

| 用例 | 结果 |
|------|------|
| `SelfTradePreventionTest`（含 preventedMatches） | PASS |
| 同账户自成交 EXPIRE_TAKER → buy=`EXPIRED` | PASS |
| `GET /myPreventedMatches` 返回 taker/maker/mode | PASS |
| 冒烟汇总 | PASS（`M65_SMOKE_PASS=True`） |

## 范围外

- tradeGroupId 与真实成交组关联  
- 跨账户 STP（LOCAL 同账户）  
- **不**标记 production-ready  
