# ARCH-004 资金账本与清算

| 文档编号 | ARCH-004 |
| 版本 | 0.1.0 |

## 1. 设计背景

数字资产交易所最大风险是资金不一致。账本必须是权威，余额是投影。

## 2. 业务目标

复式记账、原子提交、幂等、冻结/解冻、成交结算、手续费、撤单退款、对账。

## 3. 架构原则

- 禁止改历史分录；冲正用新分录。
- 禁止 float/double。
- 禁止 Redis 作为资金权威。
- 每笔 `ledger_transaction` 借贷平衡。
- `tradeId`/`reservationId` 幂等键。

## 4. 科目设计（初稿）

| 账户类型 | 说明 |
|----------|------|
| USER_AVAILABLE | 用户可用 |
| USER_FROZEN | 用户冻结 |
| FEE_REVENUE | 平台手续费收入 |
| SYSTEM_SUSPENSE | 挂账/清算过渡 |
| HOT_WALLET_SIM | 模拟钱包池 |

## 5. 典型分录

**买单冻结 quote**  
Dr USER_AVAILABLE / Cr USER_FROZEN  

**成交结算（简化）**  
释放冻结、增加 base 可用、手续费进入 FEE_REVENUE（精确分录在实现阶段用表格固化）。

## 6. 数据流

```mermaid
sequenceDiagram
  participant Clr as Clearing
  participant Led as Ledger
  participant Bal as BalanceProjection
  Clr->>Led: settle(tradeId)
  Led->>Led: insert tx + entries (same DB tx)
  Led->>Bal: apply projection
  Led-->>Clr: OK / DUPLICATE
```

## 7. 对账

定时：∑分录 vs 余额投影；订单冻结 vs reservation；差异入 `reconciliation_record`。

## 8. 风险与验收

风险：清算与撮合事件重复、部分失败。  
验收：平衡不变量测试 100% 通过才可进生产级演示。
