# M49 验收记录 — JWT refresh / logout

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | 业界 JWT + 轮换 refresh（交易所 Web/APP 会话惯例；非币安专有协议） |
| 服务 | core `:18091`；Flyway `V18__auth_refresh_tokens.sql` |

## 语义

| 行为 | 说明 |
|------|------|
| login/register | 返回 `accessToken` + `refreshToken`（明文仅一次）；库内 SHA-256 |
| refresh | 校验未吊销未过期 → 轮换：吊销旧码、签发新 access/refresh |
| logout | 传 `refreshToken` 吊销该码；仅 Bearer 且无 body → 吊销该用户全部 |
| 复用已轮换 refresh | 401 `INVALID_REFRESH` |

## 已交付

- `auth_refresh_tokens` + `RefreshTokens` / `AuthService.refresh|logout`
- `POST /api/v1/auth/refresh`、`/logout`
- 前端持久化 refresh、hydrate 自动续期、logout 调 API
- 单测 `RefreshTokensTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `RefreshTokensTest` | PASS |
| Flyway V18 | PASS（version=18） |
| register 含 refresh → 轮换成功 → 旧码 401 → logout 后 401 | PASS |
| `npm run build` | PASS |
| 冒烟汇总 | PASS（`M49_SMOKE_PASS=True`） |

## 范围外

- refresh 家族盗用检测（reuse 后吊销全家）、HttpOnly Cookie、设备指纹  
- **不**标记 production-ready  
