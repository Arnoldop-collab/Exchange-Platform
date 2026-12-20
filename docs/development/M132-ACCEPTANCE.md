# M132 验收记录 — Spot 子账户 assets v3/v4

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `GET /sapi/v3/sub-account/assets` / `GET /sapi/v4/sub-account/assets` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| email | 必填；主账户下虚拟子账户 |
| v3 | `free/locked/freeze/withdrawing` 为数值 |
| v4 | 同上字段为字符串 |
| freeze | LOCAL 恒 `0` / `"0"`（无独立 freeze 余额桶） |
| withdrawing | 同源 status=7 Pending Top-Up 汇总 |
| 冻结子账户 | DISABLED 仍可查资产（主账户可见性） |
| 零余额 | 默认省略（与 getUserAsset 非过滤模式一致） |

## 已交付

- `SubAccountService.assets`
- Controller v3/v4 路径别名
- RateLimit UID 60 → LOCAL cap 40
- `SubAccountServiceTest` / `RateLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| 单测 assets v3/v4 + email 校验 + 限频 | PASS |
| 冒烟 deposit 后 v3 数值 / v4 字符串 | PASS |
| 冻结后仍可查 assets | PASS |
| 缺 email | 拒绝 |

## 范围外

- 杠杆/合约资产  
- 合约模拟（继续延后至 M133+）  
- **不**标记 production-ready  
