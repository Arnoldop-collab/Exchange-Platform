# M17 验收记录 — 风控/运营后台（审计）

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | 交易所运营后台只读审计 + 用户状态管控（公开产品能力思想） |
| 服务 | core `:18091`、admin web `:5174` |

## 已交付

| 能力 | 说明 |
|------|------|
| `V10` bootstrap | LOCAL `admin@local.dev` / `Admin123!` + ADMIN 角色 |
| `GET /api/v1/admin/audit-logs` | 审计日志（ADMIN/RISK） |
| `GET /api/v1/admin/users` | 用户列表含角色 |
| `GET /api/v1/admin/orders` | 全站订单只读 |
| `PUT .../users/{id}/status` | ACTIVE/DISABLED（ADMIN；禁自禁） |
| 对账审计 | `ADMIN_RECONCILE` 写入 audit_logs |
| `exchange-admin` | 登录 + 审计/用户/订单 Tab + 对账按钮 |

## 已验证

| 用例 | 结果 |
|------|------|
| `AdminQueryServiceTest` | PASS |
| `npm --prefix frontend/exchange-admin run build` | PASS |
| 实机 admin 登录 roles=ADMIN | PASS |
| 实机 audit/users/orders | PASS |
| 实机 reconciliation + audit `ADMIN_RECONCILE` | PASS |
| 普通 USER 访问 admin → 403 | PASS |

## 范围外

- 完整 RBAC 矩阵、提现审批流、IP 审计、强制改密 bootstrap  
- **不**标记 production-ready  
