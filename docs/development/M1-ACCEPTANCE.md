# M1 验收记录 — 用户 / 账户 / JWT / RBAC

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-14 |
| 服务 | exchange-core `:18091` |

## 已验证

| 用例 | 结果 |
|------|------|
| Flyway `V1__identity_account.sql`（schema `exchange`） | PASS |
| `POST /api/v1/auth/register` 创建 USER + LOCAL SPOT 账户并返回 JWT | PASS |
| `POST /api/v1/auth/login` | PASS |
| `GET /api/v1/auth/me`（Bearer） | PASS |
| 重复邮箱注册 → `409 EMAIL_EXISTS` | PASS |

## 技术要点

- BCrypt 密码；JWT Access Token TTL 900s
- RBAC：`USER/ADMIN/RISK/OPS`；管理路径预留 `ROLE_ADMIN`
- PostgreSQL `search_path=exchange`；UUID TypeHandler
- 审计：`USER_REGISTER` / `USER_LOGIN` 写入 `audit_logs`

## 未做（后续）

- Refresh Token 旋转
- 2FA
- 前端登录页对接
