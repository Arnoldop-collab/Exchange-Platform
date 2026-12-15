# M15 验收记录 — TOTP 二次验证（MFA）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance 账户 2FA（Authenticator TOTP）公开语义 |
| 服务 | exchange-core `:18091`、web `:5173` |

## 已交付

| 能力 | 说明 |
|------|------|
| `V9__user_mfa_totp.sql` | `user_mfa`；secret Base32 LOCAL 存库（后续 KMS） |
| RFC 6238 TOTP | HMAC-SHA1 / 30s / 6 位；±1 窗口 |
| `POST /api/v1/mfa/setup\|enable\|disable` | 登录后绑定/开启/关闭；审计日志 |
| `GET /api/v1/mfa/status` | 是否已开启 |
| 登录 | 开启后无码 → `MFA_REQUIRED`；错码 → `INVALID_MFA_CODE` |
| 前端 | 登录页二次输入；交易页开启/关闭 2FA |

## 已验证

| 用例 | 结果 |
|------|------|
| `TotpTest`（RFC 向量 + 往返） | PASS |
| `npm run build` | PASS |
| 实机 setup → enable → 无码登录 `MFA_REQUIRED` | PASS |
| 实机带 totpCode 登录成功 `mfaEnabled=true` | PASS |

## 范围外

- 短信/邮箱 OTP、备份恢复码、secret KMS  
- 强制全员 MFA 策略  
- **不**标记 production-ready  
