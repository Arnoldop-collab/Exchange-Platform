# ARCH-009 交易核心一致性协议（Ledger × OMS × Matching）

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-009 |
| 版本 | 0.1.0 |
| 状态 | Accepted（M0 审核通过后生效） |
| 对标 | 行业现货交易链路：受理 → 风控 → 冻结 → 撮合 → 清算 → 账本 |

---

## 1. 目标

在实现任何撮合/账本代码前，固定三者之间的**命令、事件、幂等键与资金语义**，避免后期协议漂移。

## 2. 权威分工

| 系统 | 权威内容 | 非职责 |
|------|----------|--------|
| OMS | 用户可见订单投影、受理编排、clientOrderId 幂等 | 订单簿撮合 |
| Matching | 簿内数量/价格/时间优先结果、trade 生成、sequence | 改用户余额 |
| Ledger | 资金真相（分录）、冻结/结算/解冻 | 决定成交价 |

## 3. 标识规范（对齐公开现货 API 语义）

| ID | 生成方 | 说明 |
|----|--------|------|
| `clientOrderId` | 客户端 / OMS | 用户侧幂等，账号+symbol 唯一 |
| `orderId` | OMS | 全局订单号 |
| `engineOrderId` | Matching | 引擎内订单号（可与 orderId 相同或映射） |
| `tradeId` | Matching | 成交唯一 ID |
| `sequenceId` | Matching | 每 symbol 单调递增 |
| `reservationId` | Ledger | 冻结单号 |
| `ledgerTxId` | Ledger | 账本事务号 |
| `idempotencyKey` | 调用方 | 资金与命令去重 |

## 4. 命令与事件（Kafka 分区键 = symbol）

### 4.1 OrderCommand（OMS → Matching）

```text
PlaceOrder { orderId, clientOrderId, accountId, symbol, side, type, tif, price, qty, reservationId, ts }
CancelOrder { orderId, symbol, accountId, ts }
```

### 4.2 MatchingEvent（Matching → OMS / Clearing / Market）

```text
OrderAccepted | OrderRejected | OrderCanceled
TradeGenerated { tradeId, symbol, price, qty, takerOrderId, makerOrderId, takerSide, sequenceId }
OrderUpdated   { orderId, executedQty, leavesQty, status, sequenceId }
```

**发布约束**：Journal 落盘成功后才对外发布；下游必须按 `tradeId` / `sequenceId` 幂等。

## 5. 资金协议

### 5.1 下单冻结

- BUY：冻结 `quote ≈ price * qty`（市价按保护价或名义上限，OPEN）
- SELL：冻结 `base = qty`
- 失败：不发 PlaceOrder

### 5.2 成交结算（Clearing 调 Ledger）

同一 DB 事务内：

1. 释放对应冻结
2. 资产互换（buyer base↑ quote↓；seller 相反）
3. 手续费入 `FEE_REVENUE`
4. idempotency = `settle:trade:{tradeId}`

### 5.3 撤单

Matching 确认 `canceledQty` 后，Ledger `release` 剩余冻结；已成交部分不可释放。

## 6. 订单状态投影规则

OMS 只接受**向前**状态机转换（见 PRD-003）。事件乱序时丢弃 `sequenceId` 更旧的更新。

## 7. 不变量（测试必须覆盖）

1. 同一 `tradeId` 只结算一次  
2. 同一 `clientOrderId` 不二次冻结  
3. 成功 ledger_tx 借贷平衡  
4. `executedQty <= origQty`  
5. 不可撤销已成交数量  

## 8. 与 Binance 公开 API 的关系

- 字段命名与错误码**风格参考**公开 Spot API，便于学习与 Adapter 对齐  
- **不**复制内部实现；本地撮合与 Testnet Adapter 数据隔离（ADR-010）
