# M105 验收记录 — Spot 提现 Tag / Memo（withdrawTag）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `withdrawTag` / `sameAddress`；提现 `addressTag` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| withdrawTag | 来自 `capital_network_limits.withdraw_tag`；默认 `false` |
| sameAddress | 废弃字段镜像：与 `withdrawTag` 同值 |
| memoRegex | `withdrawTag=true` → memo 正则；否则空串 |
| assertAddressTag | true 且缺 tag → `TAG_REQUIRED`；false 且非空 tag → `TAG_NOT_SUPPORTED` |
| LOCAL ops | `POST /ops/capital/network/flags` 可更新 `withdrawTag` |
| 接线 | simulate withdraw / apply / wallet withdraw |

## 已交付

- Flyway `V54__capital_network_withdraw_tag.sql`
- `CapitalConfigService.assertAddressTag` + getall 投影
- ops flags 扩展 `withdrawTag`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest`（含 Tag 用例） | PASS |
| 冒烟：默认拒 tag；开启后缺 tag 拒；带 tag 可提 | PASS（`M105_SMOKE_PASS=True`） |

## 范围外

- 主网签名扣费 / 真链 memo 校验  
- **不**标记 production-ready  
