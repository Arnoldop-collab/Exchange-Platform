# M82 验收记录 — Spot 提现地址白名单

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/capital/withdraw/address/list` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| list | 返回账户提现地址白名单 |
| add/remove | LOCAL ops；仅 `network=LOCAL`（主网提现关闭） |
| 闸门 | 某币种有白名单时，simulate withdraw 必须提供匹配且 `whiteStatus=true` 的地址 |
| 主网 | 真实提现/签名仍关闭 |

## 已交付

- Flyway `V38__withdraw_address_whitelist.sql`
- `WithdrawAddressService` + Capital/Wallet controller 闸门

## 已验证

| 用例 | 结果 |
|------|------|
| `WithdrawAddressServiceTest` | PASS |
| add/list；无地址/非白名单拒绝；白名单地址 simulate 成功；非 LOCAL 网络拒绝 | PASS |

## 范围外

- 主网提现；LOCAL apply → **M83**  

- 合约模拟  
- **不**标记 production-ready  
