# ARCH-011 成交清算（Trade Settlement）

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-011 |
| 版本 | 1.0.0 |
| 状态 | Draft · 待评审 |

---

## 1. 目标

将 Matching 产生的 `TradeGenerated` 转为**唯一、可审计、借贷平衡**的账务与订单结果。

## 2. 结算步骤（同一 DB 事务）

1. 按 `tradeId` 幂等短路  
2. 锁定 maker/taker 订单行  
3. 计算 quoteAmount、makerFee、takerFee（quote 计价，对标公开手续费模型可配置）  
4. `settleBuyFromReservation` / `settleSellFromReservation`  
5. 推进双方 `executedQty` / status  
6. 若 FILLED → `release` 剩余冻结  
7. INSERT `trades`（含 fee 字段）  

失败必须整单回滚；禁止半结算。

## 3. 幂等键

| 操作 | Key |
|------|-----|
| 买边结算 | `settle:trade:{tradeId}:buy` |
| 卖边结算 | `settle:trade:{tradeId}:sell` |
| 全成释放 | `order-fill-release:{orderId}` |
| 成交行 | `trades.trade_id` UNIQUE |

## 4. 手续费

- 记入 `FEE_REVENUE`  
- 买方付费从 quote 冻结中扣；卖方从 quote 所得扣  
- 账户成交查询返回 Binance 风格 `commission` / `commissionAsset`

## 5. 对账点

- trade 行存在 ⇔ 两边 settle 幂等键存在（或同事务保证）  
- Σ fee == FEE_REVENUE 增量  

## 6. 现状

M4/M5 已实现同步清算路径；目标态改为消费 Kafka + Outbox，仍保持本文件事务语义。
