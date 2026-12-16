# M42 验收记录 — MFA 一次性备份码

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | 公开 MFA 恢复码实践（交易所常见「备份码」能力；非专有协议） |
| 服务 | core `:18091`；Flyway `V17__mfa_backup_codes.sql` |

## 语义

| 行为 | 说明 |
|------|------|
| enable | 校验 TOTP 后签发 8 个 `XXXX-XXXX` 明文码（仅此响应展示）；库内仅存 BCrypt hash |
| login / disable | `totpCode` 可为 6 位 TOTP **或** 未使用备份码（一次性消费） |
| regenerate | **仅**接受 TOTP；作废全部未用码并重新签发 |
| status | `backupCodesRemaining` = 未使用码数量 |

## 已交付

- `user_mfa_backup_codes` + `MfaBackupCodes` / `MfaService` / `MfaController`
- 前端登录接受备份码；Trade 页展示剩余数、再生与一次性明文列表
- 单测 `MfaBackupCodesTest`

## 已验证

| 用例 | 结果 |
|------|------|
| `MfaBackupCodesTest` | PASS |
| Flyway V17 启动迁移 | PASS（`flyway_schema_history` version=17 success） |
| enable → 8 codes；status remaining=8 | PASS |
| 备份码登录 → remaining=7；复用同码 → 401 | PASS |
| regenerate（TOTP）→ 新 8 码；旧码 401；新码登录 200 | PASS（`M42_SMOKE_PASS=True`） |
| `npm run build` | PASS |

## 范围外

- secret / 备份码 KMS、强制全站 MFA、邮件投递备份码  
- **不**标记 production-ready  
