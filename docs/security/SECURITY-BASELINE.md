# 安全基线

1. 禁止仓库内真实 API Key / 私钥 / 主网助记词。
2. 密钥仅 `.env` / 密钥管理，且 `.env` gitignore。
3. 密码 Argon2id 或 BCrypt；禁止可逆加密存密码。
4. 所有资金写操作审计。
5. 管理接口独立授权。
6. 依赖定期扫描（后期 CI）。
7. HTTPS 在部署层终止（后期）。
8. 默认关闭主网提现与真实签名。
9. SQL 使用参数绑定。
10. 前端不持久化 refresh token 于 localStorage 明文长期存放（建议偏好内存 + 安全策略，OPEN）。
