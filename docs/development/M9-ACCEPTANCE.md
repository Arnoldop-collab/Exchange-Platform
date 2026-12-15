# M9 验收记录 — API Key + HMAC（对标币安公开签名语义）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot 公开 API Key 头 + HMAC-SHA256 思想；ARCH-016 |
| 服务 | exchange-core `:18091` |

## 已交付

| 能力 | 说明 |
|------|------|
| `V7__api_keys.sql` | 用户 API Key / Secret；禁止 WITHDRAW 权限 |
| 管理 API（JWT） | `POST/GET/DELETE /api/v1/apiKeys`；secret **仅创建时返回一次** |
| 签名请求 | 头：`X-MBX-APIKEY` / `X-MBX-TIMESTAMP` / `X-MBX-SIGNATURE` / 可选 `X-MBX-RECVWINDOW` |
| 载荷 | `timestamp + "\n" + METHOD + "\n" + path[?query] + "\n" + body` |
| 权限 | GET 需 READ；写操作需 TRADE；与 JWT 并存 |
| 安全 | recvWindow 默认 5s 上限 60s；常量时间比较；不记录 secret |

## 签名示例（PowerShell）

```powershell
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$method = 'GET'
$path = '/api/v1/balances'
$body = ''
$payload = "$ts`n$method`n$path`n$body"
$hmac = New-Object System.Security.Cryptography.HMACSHA256
$hmac.Key = [Text.Encoding]::UTF8.GetBytes($apiSecret)
$sig = ([BitConverter]::ToString($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes($payload)))).Replace('-','').ToLower()
# Headers: X-MBX-APIKEY, X-MBX-TIMESTAMP=$ts, X-MBX-SIGNATURE=$sig
```

## 已验证

| 用例 | 结果 |
|------|------|
| `HmacSignerTest` | PASS |
| 既有过滤器/OMS 单测 | PASS |
| 实机 JWT 创建 apiKey（secret 仅一次） | PASS |
| 实机 HMAC `GET /balances` → OK | PASS |
| 实机错误签名 / 吊销后拒绝 | PASS |

## 范围外 / 诚实缺口

- MFA、IP 白名单、secret KMS 加密存储（LOCAL 明文存库，**生产不可接受**）  
- 提现类权限永远关闭  
- 前端 API Key 管理 UI  

**不**标记 production-ready。
