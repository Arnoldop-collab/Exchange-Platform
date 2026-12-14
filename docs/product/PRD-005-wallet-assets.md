# PRD-005 资产、账本与钱包

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-005 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

---

## 1. 业务目标

建立以**复式账本为权威**的资金体系：余额冻结/解冻、成交结算、手续费、模拟充提与对账；展示余额为可重建投影。本地模拟资产与 Binance Testnet 账户严格隔离。

---

## 2. 用户角色与功能

| 角色 | 功能 |
|------|------|
| 用户 | 资产总览、模拟充值/提现申请、流水查询 |
| 运营 | 审核提现（模拟）、资产配置、对账报告 |
| 系统 | 定时对账、结算、审计 |

**核心功能**

- 资产列表与可用/冻结余额
- 下单预冻结、撤单解冻、成交结算
- 复式记账（借贷平衡）
- 模拟充值 / 模拟提现
- 内部转账（同用户账户类型间，可选）
- 对账与差异报告

---

## 3. 业务流程

### 3.1 下单冻结 → 成交结算

```mermaid
sequenceDiagram
  participant OMS
  participant Led as Ledger
  participant ME as Matcher
  participant Clr as Clearing

  OMS->>Led: reserve(idempotencyKey)
  Note over Led: 借:用户可用 贷:用户冻结(或等价分录)
  ME-->>Clr: TradeEvent
  Clr->>Led: settle(tradeId)
  Note over Led: 释放冻结、资产互换、手续费入平台账户
```

### 3.2 模拟充值

```mermaid
flowchart TD
  A[用户申请模拟充值] --> B[生成 deposit 记录 PENDING]
  B --> C[系统自动入账或运营确认]
  C --> D[账本分录: 借资产池/系统 贷用户]
  D --> E[更新余额投影 COMPLETED]
```

---

## 4. 状态机

**充值**: `PENDING → COMPLETED | FAILED | CANCELED`  
**提现**: `PENDING → APPROVED → PROCESSING → COMPLETED | REJECTED | FAILED`  
**冻结单**: `OPEN → PARTIAL_RELEASED → CLOSED | EXPIRED`

---

## 5. 数据模型（摘要）

- `assets` / `symbols`
- `ledger_account` / `ledger_transaction` / `ledger_entry`
- `account_balance`（投影）
- `balance_reservation`
- `settlement_record` / `reconciliation_record`
- `deposit_orders` / `withdraw_orders`

金额字段一律 `NUMERIC(36,18)` 量级，业务层 `BigDecimal`。

---

## 6. 异常场景

| 场景 | 处理 |
|------|------|
| 余额不足 | 拒绝冻结 |
| 重复结算同一 tradeId | 幂等跳过 |
| 提现超额 | 拒绝 |
| 对账不平 | 告警 + 差异报告，禁止静默抹平 |

---

## 7. 验收标准

- [ ] 任意成功账务借贷平衡
- [ ] 成交不重复结算
- [ ] 撤单正确释放剩余冻结
- [ ] Redis 不作为资金权威
- [ ] 无私钥/真实提现默认路径

---

## 8. OPEN QUESTIONS

1. OPEN：模拟充值是否免审自动到账？
2. OPEN：手续费从 base 还是 quote 扣取的最终规则？
3. OPEN：是否允许负余额（不允许为默认假设，待确认）？
4. OPEN：Testnet 余额是否只读镜像展示？

---

## 9. 技术风险

账本与 OMS/撮合协议不一致导致资金漂移 → M2 前完成三者一致性设计（见 ARCH-004）。
