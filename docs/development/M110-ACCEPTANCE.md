# M110 验收记录 — Spot 充值地址列表 coin / isDefault

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `GET /sapi/v1/capital/deposit/address/list`（`coin` 必填；`isDefault` 0/1） |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| coin | 必填；缺省 → `COIN_REQUIRED` |
| isDefault | 整数 `1`（LOCAL 仅一条默认地址）；非 boolean |
| ensure | LOCAL：仅为该 `coin` 合成地址（不再扫全市场） |
| url/network | 保留 LOCAL 扩展投影（与 M109 同源 url） |

## 已交付

- `CapitalConfigService.depositAddressList` 对齐币安必填 coin + isDefault int
- Controller `@RequestParam String coin`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceAddressListTest` | PASS |
| 冒烟：缺 coin → COIN_REQUIRED；ensure 后 isDefault=1 + url | PASS（`M110_SMOKE_PASS=True`） |

## 范围外

- 多网络多地址默认切换  
- **不**标记 production-ready  
