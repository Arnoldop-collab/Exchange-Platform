# M14 验收记录 — API Key IP 白名单 + REST 限频

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot API Key IP 限制思想 + 请求权重限流响应头 |
| 服务 | exchange-core `:18091` |

## 已交付

| 能力 | 说明 |
|------|------|
| `V8__api_key_ip_allowlist.sql` | `api_keys.ip_allowlist`；空=不限制 |
| 创建/更新 | `POST /api/v1/apiKeys` 可带 `ipAllowlist`；`PUT .../ipAllowlist` |
| HMAC 校验 | 客户端 IP（含 `X-Forwarded-For` 首跳）不在名单 → `IP_NOT_ALLOWED` 403 |
| 限频 | 进程内滑动窗口权重；头 `X-MBX-USED-WEIGHT-1M`；超限 `429` + `Retry-After` |
| 权重 | 默认 1；`POST/DELETE /order(s)` 权重 5；默认 RPM=600 |

## 已验证

| 用例 | 结果 |
|------|------|
| `IpAllowlistTest` | PASS |
| `RateLimitServiceTest` | PASS |
| `HmacSignerTest` | PASS |
| Flyway V8 启动 | PASS（健康检查 UP） |
| 实机 allowlist 外 IP → `403 IP_NOT_ALLOWED` | PASS |
| 清空白名单后 HMAC GET balances → 200 | PASS |
| 响应头 `X-MBX-USED-WEIGHT-1M` | PASS |

## 范围外

- CIDR 网段、多实例 Redis 限频、MFA、secret KMS  
- **不**标记 production-ready  
