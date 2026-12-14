# ARCH-009 金融不变量（Financial Invariants）

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-009-FI |
| 版本 | 1.0.0 |
| 状态 | Draft · 待评审 |
| 关联 | ARCH-004、ARCH-009-trading-core-protocol、ARCH-011 |

> 文件名按生产级文档集命名。与 `ARCH-009-trading-core-protocol.md` 互补：本文件定义**资金数学不变量**，协议文件定义**跨系统协作**。

---

## 1. 目标

用可测试的不变量约束账本、冻结、结算与余额投影，使任意时刻资金可核对、可追溯。

## 2. 符号

- \(A_u(a)\)：账户 \(u\) 资产 \(a\) 的 available 投影  
- \(F_u(a)\)：frozen 投影  
- \(L(c,a)\)：科目 \(c\) 资产 \(a\) 分录净额（credit − debit 或按实现约定，但全局守恒）  
- \(R\)：开放冻结单 remaining 之和  

## 3. 核心不变量

| ID | 不变量 | 测试方式 |
|----|--------|----------|
| FI-1 | 任一成功 `ledger_tx`：Σdebit = Σcredit | 单测 + 入库后 SQL 校验 |
| FI-2 | 已过账分录不可 UPDATE/DELETE | 权限/触发器或应用层拒绝 + 审计 |
| FI-3 | 纠错仅允许反向分录 | 代码审查 + 禁止直接改余额 API |
| FI-4 | \(A_u(a) \ge 0,\ F_u(a) \ge 0\) | 每次投影更新断言 |
| FI-5 | 用户侧 \(A+F\) 变动必有对应分录 | 对账作业 |
| FI-6 | 开放 reservation：\(F_u(a) \ge \sum remaining\) | 对账作业 |
| FI-7 | 同一 `idempotency_key` 至多一笔有效过账 | DB 唯一约束 |
| FI-8 | 同一 `tradeId` 买卖边各结算一次 | settle 幂等键 |
| FI-9 | `executedQty ≤ origQty` | Clearing 断言 |
| FI-10 | 禁止 float/double 金额 | 静态检查 + BigDecimal 规范 |

## 4. 生命周期资金等式（现货）

### 4.1 下单冻结（BUY quote / SELL base）

\[
A \downarrow = F \uparrow = reserveAmount
\]

### 4.2 成交结算（BUY）

消耗冻结 \(quoteCost + fee\)，增加 base available；SELL 对称。

### 4.3 全成/撤单剩余

\[
release(remaining) \Rightarrow F \downarrow,\ A \uparrow
\]

全成后若存在价格改善或未用 fee buffer，必须 release，禁止长期悬挂冻结。

## 5. 对账检查（最低集）

1. `balances` vs `ledger_entries` 重算投影  
2. `Σ trades.qty` per order vs `orders.executed_qty`  
3. 开放 `balance_reservations.remaining` vs 订单未完成名义  
4. `FEE_REVENUE` 累计 vs Σ trade fees  

失败：告警 + 阻断提现（未来）+ 人工票。

## 6. 明确非目标

- 不在本文件定义链上托管密钥算法细节（见 ARCH-014）  
- 不声称已通过外部审计  

## 7. 实现映射（当前仓库）

| 不变量 | 现状 |
|--------|------|
| FI-1,7,8,9 | 已有代码路径与部分测试 |
| FI-2,5,6 | 依赖纪律与后续对账任务 |
| FI-10 | Java BigDecimal；需禁 float 门禁 |
