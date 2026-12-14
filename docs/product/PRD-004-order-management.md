# PRD-004 订单管理（OMS）

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-004 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

---

## 1. 业务目标

OMS 作为订单生命周期的系统记录与编排中心：受理、校验编排、状态投影、查询与对账入口；撮合引擎负责簿内匹配，OMS 不轮询数据库做高频撮合。

---

## 2. 职责边界

| OMS 负责 | OMS 不负责 |
|----------|------------|
| 入参校验、幂等、状态投影 | 订单簿价格-时间优先匹配 |
| 驱动冻结/解冻请求 | 最终资金权威（账本负责） |
| 对用户提供订单/成交查询 | 行情聚合 |
| 撤单请求编排 | 跨分区双写撮合 |

---

## 3. 业务流程

```mermaid
flowchart LR
  A[API 下单/撤单] --> B[OMS]
  B --> C[Risk]
  B --> D[Ledger Reserve]
  B --> E[Kafka: order.commands]
  E --> F[Matching Engine]
  F --> G[Kafka: order.events / trade.events]
  G --> B
  G --> H[Clearing]
  B --> I[(orders / order_events)]
```

---

## 4. 系统交互：撤单

```mermaid
sequenceDiagram
  participant U as User
  participant OMS as OMS
  participant ME as Matcher
  participant Led as Ledger

  U->>OMS: cancel(orderId)
  OMS->>OMS: 状态可撤?
  OMS->>ME: CancelCommand
  ME-->>OMS: CancelAck(canceledQty) / Reject
  alt 成功
    OMS->>Led: release residual reservation
    OMS->>OMS: 状态 -> CANCELED / PARTIALLY_FILLED+CANCELED
  end
```

---

## 5. 数据模型（摘要）

- `orders`：业务订单投影  
- `order_events`：状态变更事件（追加写）  
- `trades`：成交投影（由清算/撮合事件生成）  
- `idempotency_records`：key → response  

字段关键：`user_id`, `symbol`, `side`, `type`, `tif`, `price`, `orig_qty`, `executed_qty`, `cum_quote`, `status`, `client_order_id`, `sequence_id`。

---

## 6. 异常场景

| 场景 | 处理 |
|------|------|
| 撤已终态订单 | 返回当前快照，错误码 ORDER_FINISHED |
| 重复撤单 | 幂等成功 |
| 命令超时未 ACK | 可查询对账；不自动二次冻结 |
| 事件乱序 | 按 sequence_id / 版本号丢弃旧事件 |

---

## 7. 验收标准

- [ ] 下单/撤单/查询 OpenAPI 完整
- [ ] clientOrderId 幂等
- [ ] 订单事件可追溯
- [ ] 与撮合、账本对账字段一致

---

## 8. 开放假设

1. 用户可见订单列表默认最近 90 天，更早进归档表（后期）。
2. 批量撤单上限假设 100 笔/请求。

---

## 9. 技术风险

OMS 若同步阻塞等待撮合过久 → 采用异步事件 + 查询最终一致，对用户提供明确“受理中”语义（第一版可同步等待短超时）。
