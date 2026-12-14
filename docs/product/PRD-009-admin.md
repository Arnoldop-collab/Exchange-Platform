# PRD-009 运营管理后台（Admin）

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-009 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

---

## 1. 业务目标

为运营、风控、系统管理员提供权限可控、可审计的管理能力；资金相关操作必须鉴权、留痕，关键操作可配置审批。

---

## 2. 功能清单

| 模块 | 能力 | 优先级 |
|------|------|--------|
| 用户 | 查询、禁用、解锁、角色 | P0 |
| 资产/交易对 | 上下架、精度、手续费 | P0 |
| 订单/成交 | 只读查询 | P0 |
| 账本 | 流水查询、对账报告 | P0 |
| 充提 | 模拟提现审核 | P1 |
| 风控规则 | CRUD、启停 | P1 |
| API Key | 代管吊销 | P2 |
| 系统参数 | 配置中心只读/受控写 | P1 |
| 审计 | 操作日志检索 | P0 |
| 监控入口 | 链接 Grafana | P1 |

---

## 3. 业务流程（资金敏感操作）

```mermaid
sequenceDiagram
  participant Op as Operator
  participant Admin as Admin API
  participant Apr as Approval(可选)
  participant Aud as Audit

  Op->>Admin: 申请操作
  Admin->>Apr: 若需审批
  Apr-->>Admin: approved
  Admin->>Admin: 执行
  Admin->>Aud: 记录 before/after
```

---

## 4. 权限要求

- 独立 Admin 角色，与普通用户 Token 隔离（可用同一 Issuer 不同 audience/role）。
- 最小权限原则；资金写操作双人审批为 OPEN。

---

## 5. 验收标准

- [ ] 无权限用户无法访问管理 API
- [ ] 资金相关写操作 100% 审计
- [ ] 管理端不展示或存储真实私钥/Testnet Secret 明文

---

## 6. OPEN QUESTIONS

1. OPEN：Admin 是否独立登录入口与域名？
2. OPEN：提现审核是否 M6 必须人工？
