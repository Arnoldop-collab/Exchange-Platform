# ARCH-003 撮合引擎

| 文档编号 | ARCH-003 |
| 版本 | 0.2.0 |
| 更新日期 | 2026-12-17 |

## 1. 设计背景

撮合是交易所正确性与性能核心。第一阶段 Java 独立进程；无性能数据前不重写 Rust。

## 2. 业务目标

价格优先、同价 FIFO；支持 LIMIT/MARKET、GTC/IOC/FOK、部分成交、撤单、**iceberg 可见切片**（耗尽后刷新并失时间优先）；Snapshot + Event Log 恢复；确定性回放。

## 3. 架构原则

- 每 symbol 单写者线程/队列。
- 内存订单簿；不以 DB 轮询撮合。
- 先持久化再对外发布不可恢复成交事实。
- 禁止多线程无序写同一订单簿。

## 4. 组件职责

| 组件 | 职责 |
|------|------|
| MatchingController | LOCAL：HTTP Place/Cancel/depth（生产目标→Kafka CommandConsumer） |
| MatchingEngine / SymbolMatcher | 单写者撮合循环 |
| OrderBook / BookOrder | Bids 降序 / Asks 升序 + FIFO；iceberg `visibleQty` |
| EventJournal | 追加事件日志（含 icebergQty） |
| SnapshotStore | 定期快照 |
| Publisher | 发布 trade/book/order 事件（目标 Kafka） |

## 5. 订单簿结构

```mermaid
flowchart TB
  OB[OrderBook Symbol]
  OB --> BIDS[Bids: TreeMap price DESC]
  OB --> ASKS[Asks: TreeMap price ASC]
  BIDS --> BQ[Queue FIFO orders]
  ASKS --> AQ[Queue FIFO orders]
```

## 6. 撮合算法（摘要）

1. 新订单进入 MatchingLoop。
2. 反复与对手盘最优价比较直至不可成交或数量耗尽。
3. 成交价取 resting（被动）价；生成 Trade + 数量更新。
4. 剩余按 TIF：GTC 入簿；IOC 取消；FOK 若不能全成则整单回滚不入簿。

## 7. 数据流 / 时序

```mermaid
sequenceDiagram
  participant C as Core
  participant K as Kafka
  participant M as Matcher
  participant J as Journal
  C->>K: OrderCommand
  K->>M: poll
  M->>J: append events
  M->>K: TradeEvent/OrderEvent
  K->>C: clearing/OMS project
```

## 8. 故障恢复

1. 加载最近 Snapshot。
2. 从 snapshotOffset+1 Replay Journal。
3. 校验校验和/sequence。
4. 恢复消费位点（需 fencing）。

## 9. 异常处理

- 非法命令：NACK 事件 + 拒绝原因。
- 发布失败：本地已持久化，重试发布；下游幂等。

## 10. 安全 / 可用性

- 管理端口与交易端口分离（后期）。
- 单活租约；节点崩溃由运维/编排拉起后恢复。

## 11. 技术风险

Journal 磁盘瓶颈；错误发布未落盘成交；时钟与顺序假设被破坏。

## 12. 验收标准

- [ ] 单测覆盖撮合与状态恢复一致性
- [ ] 并发下单同一 symbol 结果可复现（同输入序）
- [ ] M0 仅骨架启动，不宣称撮合完成
