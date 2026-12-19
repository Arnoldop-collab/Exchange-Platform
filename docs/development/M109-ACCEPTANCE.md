# M109 验收记录 — Spot 充值地址 depositEnable / url / amount

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `GET /sapi/v1/capital/deposit/address`（`amount`/`url`）；depositEnable |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| depositEnable/busy | 取址前 `assertDepositAllowed` → `DEPOSIT_DISABLED` / `NETWORK_BUSY` |
| amount | 可选；≤0 → `INVALID_AMOUNT`；`LIGHTNING` 缺 amount → `AMOUNT_REQUIRED` 后仍 `UNSUPPORTED_NETWORK` |
| url | `local://explorer/{coin}/{address}`（address + address/list 同源） |

## 已交付

- `CapitalConfigService.depositAddress(..., amount)` + `localDepositUrl`
- Controller 透传 `amount`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / AddressListTest | PASS |
| 冒烟：url 投影；LIGHTNING 缺 amount；depositEnable=false 拒 | PASS（`M109_SMOKE_PASS=True`） |

## 范围外

- 真链浏览器 URL / LIGHTNING invoice  
- **不**标记 production-ready  
