# M52 验收记录 — GET /rateLimit/order（未成交下单计数）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/rateLimit/order`；下单响应头 `X-MBX-ORDER-COUNT-*` |
| 服务 | core `:18091` |

## 语义

| 事件 | 计数 |
|------|------|
| 成功下单（非幂等回放） | +1（10s / 1d 窗） |
| 订单首次成交 | −1 |
| 撤单 / 过期 | 不变 |
| `POST /order/test` | 不计 |

LOCAL 上限：`ORDERS` 10s=50、1d=160000（低于生产币安，便于测 429）。

## 已交付

- `OrderCountLimitService`（进程内滑动窗）
- `GET /api/v1/rateLimit/order`
- `POST /order` 响应头 `X-MBX-ORDER-COUNT-10S` / `X-MBX-ORDER-COUNT-1D`
- 超限 `TOO_MANY_ORDERS` → 429
- `exchangeInfo.rateLimits` 含 `ORDERS`
- 单测 `OrderCountLimitServiceTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `OrderCountLimitServiceTest` | PASS |
| 订单相关单测回归 | PASS |
| `GET /rateLimit/order` 初值 count=0 | PASS |
| 下单后 count=1 + `X-MBX-ORDER-COUNT-10S/1D` | PASS |
| `exchangeInfo.rateLimits` 含 ORDERS | PASS |
| 冒烟汇总 | PASS（`M52_SMOKE_PASS=True`） |

## 范围外

- Redis / 多实例共享计数  
- 合约模拟（延后至 M53）  
- **不**标记 production-ready  
