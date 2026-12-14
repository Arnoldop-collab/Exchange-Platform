# PRD-006 行情系统（Market Data）

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-006 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

---

## 1. 业务目标

提供与交易核心解耦的行情能力：Ticker、深度、最新成交、K 线、WebSocket 推送；支持本地撮合行情与外部公开行情研究模式，数据来源必须可标识。

---

## 2. 功能范围

| 能力 | 说明 | 优先级 |
|------|------|--------|
| 交易对列表 | 状态、精度 | P0 |
| Ticker / 24h | 最新价、涨跌、量 | P0 |
| Order Book | 快照 + 增量 | P0 |
| 最新成交 | 实时流 | P0 |
| K 线 | 1m/5m/15m/1h/4h/1d | P0 |
| WebSocket | 订阅、心跳、重连 | P0 |
| 外部公开行情 | MARKET DATA 模式 | P1 |
| ClickHouse 历史 | 长期存储 | P2 |

---

## 3. 业务流程与数据流

```mermaid
flowchart LR
  ME[Matching Engine] -->|trade/book events| Kafka
  Kafka --> MD[Market Module]
  MD --> Redis[(Redis Snapshot)]
  MD --> PG[(PG / CH History)]
  MD --> WS[WebSocket Gateway]
  WS --> UI[exchange-web]
  EXT[Public Market Feed] -.->|mode=MARKET_DATA| MD
```

原则：行情故障不得阻塞撮合与账本。

---

## 4. 系统交互（订阅）

```mermaid
sequenceDiagram
  participant C as Client
  participant WS as WS Gateway
  participant MD as Market

  C->>WS: subscribe depth@BTCUSDT
  WS->>MD: register
  MD-->>WS: snapshot + seq
  WS-->>C: snapshot
  loop updates
    MD-->>WS: delta seq+1
    WS-->>C: incremental
  end
  C->>WS: ping/pong
```

---

## 5. 数据模型（摘要）

- `market_ticker`
- `kline_{interval}` 或统一 `klines(symbol, interval, open_time)`
- `trade_tape`（近期）
- 深度以 Redis 为主，序列号 `U/u` 风格增量

---

## 6. 异常场景

| 场景 | 处理 |
|------|------|
| 序列号缺口 | 强制重新快照 |
| 客户端慢消费者 | 背压断开或降级 |
| 外部行情中断 | 标记 stale，不冒充本地成交 |

---

## 7. 验收标准

- [ ] 本地成交可在 1s 内推送到订阅客户端（目标，压测后校准）
- [ ] 断线重连后通过快照对齐
- [ ] 数据带来源字段：`LOCAL` / `TESTNET` / `PUBLIC`
- [ ] 不以静态假成交伪装实时行情

---

## 8. OPEN QUESTIONS

1. OPEN：第一版 K 线是否只由本地成交聚合？
2. OPEN：深度档位默认 20 还是 100？
3. OPEN：是否提供类 Binance 流命名（仅风格参考）？
