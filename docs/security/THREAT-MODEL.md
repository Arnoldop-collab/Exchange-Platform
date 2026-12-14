# 威胁模型（初稿）

## 范围

本地模拟交易所 + 可选 Binance Testnet Adapter。不覆盖持牌托管生产的全部合规项。

## 资产

- 用户凭证与会话
- 模拟资金账本完整性
- Testnet API Key
- 审计日志完整性
- 管理后台特权

## 主要威胁（STRIDE 摘要）

| 威胁 | 示例 | 缓解 |
|------|------|------|
| Spoofing | Token 伪造 | 强密钥、短 TTL、轮换 |
| Tampering | 篡改订单/余额 | 账本追加、权限、审计 |
| Repudiation | 抵赖提现操作 | 全量审计 |
| Info Disclosure | 密钥进日志 | 脱敏与禁止明文密钥 |
| DoS | 刷单 | 限流、熔断 |
| Elevation | 普通用户调管理 API | RBAC |

## 残留风险

研究环境默认信任本地网络；生产演进需零信任与密钥管理系统。
