# PRD-002 用户中心与身份认证

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-002 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

---

## 1. 业务目标

提供安全、可审计的用户注册、登录、会话与权限体系，支撑交易、资产与管理后台访问控制；第一阶段以邮箱/密码 + JWT + RBAC 为主，预留 2FA 与 API Key。

---

## 2. 功能范围

| 功能 | 优先级 | 说明 |
|------|--------|------|
| 邮箱注册 | P0 | 邮箱唯一；密码强度校验 |
| 登录 / 登出 | P0 | 颁发 Access Token + Refresh Token |
| 用户资料 | P0 | 昵称、时区、语言偏好 |
| RBAC | P0 | USER / ADMIN / RISK / OPS |
| 密码修改 | P1 | 需旧密码或重置链路 |
| 登录设备/会话列表 | P1 | 可踢下线 |
| 2FA (TOTP) | P2 | 提现与敏感操作强制 |
| API Key | P2 | HMAC 签名，权限范围 |
| KYC 标记 | P2 | 后台人工状态，非真实核验 |

---

## 3. 业务流程图

```mermaid
flowchart TD
  A[访问注册页] --> B{邮箱是否已注册}
  B -->|是| C[返回已注册错误]
  B -->|否| D[创建用户 + 默认角色 USER]
  D --> E[创建现货账户与账本账户]
  E --> F[发放模拟资产赠送]
  F --> G[自动登录或跳转登录]

  H[登录] --> I[校验凭证]
  I -->|失败| J[限流 + 失败计数]
  I -->|成功| K[签发 JWT]
  K --> L[写审计日志]
```

---

## 4. 系统交互图

```mermaid
sequenceDiagram
  participant C as Client
  participant GW as Gateway
  participant Auth as Account/Auth
  participant DB as PostgreSQL
  participant Redis as Redis

  C->>GW: POST /api/v1/auth/login
  GW->>Auth: authenticate
  Auth->>DB: 查询用户哈希
  Auth->>Redis: 存储 refresh jti / 会话
  Auth-->>C: accessToken + refreshToken
  C->>GW: 业务请求 + Bearer
  GW->>GW: 验签 + 角色校验
```

---

## 5. 数据模型（摘要）

- `users`：id, email, password_hash, status, locale, timezone, created_at  
- `roles` / `user_roles` / `permissions`  
- `sessions` 或 Redis：refresh_token_jti, expires_at, device_meta  
- `api_keys`（后期）：key_id, secret_hash, permissions, ip_whitelist  
- `audit_logs`：actor, action, resource, ip, result  

详见 [ERD](../database/ERD.md)。

---

## 6. 状态机：用户状态

```mermaid
stateDiagram-v2
  [*] --> ACTIVE: 注册成功
  ACTIVE --> LOCKED: 连续失败/风控
  ACTIVE --> DISABLED: 管理员禁用
  LOCKED --> ACTIVE: 解锁/冷却结束
  DISABLED --> ACTIVE: 管理员启用
  ACTIVE --> DELETED: 注销(软删)
```

---

## 7. 异常场景

| 场景 | 处理 |
|------|------|
| 重复邮箱注册 | 409 CONFLICT |
| 密码错误 | 401；同 IP/账号限流 |
| Token 过期 | 401；客户端用 refresh 续期 |
| Refresh 重放 | 旋转 jti，旧 token 失效 |
| 权限不足 | 403 |
| 用户 DISABLED | 拒绝一切交易类接口 |

---

## 8. 验收标准

- [ ] 注册后可登录并拿到有效 JWT
- [ ] RBAC 拦截未授权管理接口
- [ ] 密码仅存不可逆哈希（Argon2id 或 BCrypt）
- [ ] 关键登录失败触发限流
- [ ] 关键认证动作写入审计日志
- [ ] 自动化：注册/登录/鉴权集成测试通过

---

## 9. 开放假设

1. 第一阶段不强制邮箱验证码（可配置开关）。
2. Access Token TTL 假设 15 分钟；Refresh 7 天。
3. 单用户默认一个现货账户；合约账户在 M7 创建。

---

## 10. 技术风险

- JWT 密钥管理不当导致伪造会话 → 使用环境变量/密钥管理，支持轮换。  
- 会话仅存前端导致无法踢人 → Refresh 侧存 Redis 黑名单/白名单。
