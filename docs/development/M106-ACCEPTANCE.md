# M106 验收记录 — Spot 地址 / Memo 正则闸门

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `capital/config/getall` `addressRegex` / `memoRegex` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| addressRegex | LOCAL 固定 `^LOCAL-[A-Z0-9]+-[a-f0-9]{16}$`；非空地址须匹配 → 否则 `INVALID_ADDRESS` |
| memoRegex | `withdrawTag=true` 时校验 tag → 否则 `INVALID_ADDRESS_TAG` |
| 空地址 | simulate 可省略地址，跳过 addressRegex |
| 接线 | simulate / apply / whitelist add |

## 已交付

- `CapitalConfigService.assertAddressFormat`
- getall 与常量 `LOCAL_ADDRESS_REGEX` / `LOCAL_MEMO_REGEX` 同源
- `WithdrawAddressService` 加白名单时同步闸门

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / `WithdrawAddressServiceTest` | PASS |
| 冒烟：坏地址拒；坏 memo 拒；合法可提 | PASS（`M106_SMOKE_PASS=True`） |

## 范围外

- 真链地址正则按币种差异化  
- **不**标记 production-ready  
