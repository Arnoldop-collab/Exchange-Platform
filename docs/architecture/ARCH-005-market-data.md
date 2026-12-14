# ARCH-005 行情架构

| 文档编号 | ARCH-005 |
| 版本 | 0.1.0 |

## 1. 背景与目标

行情与撮合解耦；支持快照+增量、K 线聚合、WS 订阅；多数据源标识。

## 2. 原则

- 异步消费成交/簿事件。
- 背压保护；序列号缺口重快照。
- LOCAL / TESTNET / PUBLIC 不混流存储。

## 3. 组件

Market Ingest → Aggregator → Redis Snapshot → WS Hub → ClickHouse Writer（后期）

## 4. 数据流

```mermaid
flowchart LR
  ME --> Kafka --> Ingest --> Agg --> Redis
  Agg --> WS
  Agg --> CH
  PublicFeed --> Ingest
```

## 5. 验收

断线重连对齐；来源字段强制；故障不影响账本。
