# 现货交易所核心架构手册（对标币安公开能力 · 结合本仓库）

| 属性 | 值 |
|------|-----|
| 版本 | 1.2.0 |
| 日期 | 2026-12-19 |
| 定位 | 面试/内训知识库；对齐公开 Spot 行为 + Exchange-Platform 实现 |
| 边界 | **不**描述币安未公开内部实现；**不**宣称本仓已生产准入 |

---

## 1. 一句话定位

**模块化单体（exchange-core）+ 独立撮合进程（matching-core）+ PostgreSQL 资金权威**，对标 Binance Spot **公开** API/过滤器/订单语义；LOCAL 模式完成「注册 → 模拟充值 → 盘前过滤 → 冻结 → 撮合 → 清算 → 行情」闭环。

---

## 2. 核心技术栈（本仓库真实选型）

| 层 | 技术 | 角色 | 权威文档 |
|----|------|------|----------|
| 前端 | React 19 + TypeScript + Vite + Ant Design + TanStack Query + Zustand + i18n | 现货 UI / 深度图 / K 线 | ADR-003 |
| 业务后端 | Java 21 + Spring Boot 3.3 + Spring Security + JDBC | 模块化单体 `exchange-core` | ADR-001/002 |
| 撮合 | Java 21 独立 JAR；单写者内存簿；iceberg 可见切片 | Place/Cancel/depth；file journal | ADR-004 |
| 资金权威 | PostgreSQL + Flyway；**仅** BigDecimal | 复式分录、订单、成交、outbox | ADR-005/007 |
| 缓存 | Redis `:16379` | **非**资金权威；限流/会话目标位 | ARCH-001 |
| 消息 | Kafka（目标）；LOCAL=HTTP MatchingClient + 进程内 Outbox relay | 命令/事件分区投递目标态 | ADR-006 |
| 安全 | JWT+refresh、TOTP MFA、API Key HMAC、IP 白名单 | 程序化与登录门禁；缺 secret KMS | ARCH-014/016 |
| 观测 | Prometheus + Grafana | Compose 已备 | ARCH-018 |
| 外部 | `binance-adapter` | Testnet only；与 LOCAL 隔离 | ADR-009/010 |
| 部署 | Docker Compose → K8s（规划） | 本地多端口 | ADR-008 / ARCH-007 |

**端口速查：** web `5173` · admin `5174` · core `18091` · matching `18092` · Redis `16379` · Postgres `5432`

---

## 3. 核心架构图

### 3.1 逻辑架构（目标态 + 现状标注）

```mermaid
flowchart TB
  subgraph clients [Clients]
    Web[exchange-web]
    API[REST_WS_Clients]
  end

  subgraph edge [Edge]
    Auth[JWT_RBAC]
  end

  subgraph core [exchange-core Modular Monolith]
    Id[identity]
    Oms[oms_filters]
    Led[ledger]
    Clr[clearing]
    Mkt[market_outbox]
    Rec[reconciliation]
  end

  ME[matching-core SingleWriter]
  PG[(PostgreSQL Authority)]
  RD[(Redis NonAuthority)]
  KF[[Kafka Target]]

  Web --> Auth
  API --> Auth
  Auth --> Id
  Auth --> Oms
  Oms -->|"reserve then Place HTTP now"| ME
  ME -->|"TradeDto sync return now"| Clr
  Clr --> Led
  Clr --> Mkt
  Oms --> PG
  Led --> PG
  Clr --> PG
  Mkt --> PG
  Rec --> PG
  Mkt -.-> RD
  Oms -.-> KF
  ME -.-> KF
```

**现状 vs 目标（面试必说清）：**

| 链路 | LOCAL 现状 | 生产目标 |
|------|------------|----------|
| OMS → Matching | `MatchingClient` HTTP | Kafka OrderCommand + 分区单写者 |
| Matching → Clearing | 同步返回 `trades[]` 后 `ClearingService.applyTrade` | TradeEvent 消费 + inbox 幂等 |
| 行情 | Outbox + 进程内 relay → 投影表 + WS | Outbox → Kafka → 行情服务 → Redis/WS/CH |
| 盘前风控 | `PreTradeFilters` 同进程 | 可演进独立 risk；顺序不变 |

### 3.2 权威边界（最重要的一张表）

```mermaid
flowchart LR
  subgraph authz [Authority]
    OMS[OMS_OrderProjection]
    MATCH[Matching_BookTruth]
    LEDGER[Ledger_MoneyTruth]
  end
  OMS -->|"Place after reserve"| MATCH
  MATCH -->|"TradeGenerated"| OMS
  MATCH -->|"never mutates balance"| LEDGER
  OMS -->|"reserve release"| LEDGER
  Clearing[Clearing] -->|"settle buy+sell"| LEDGER
```

| 系统 | 权威 | 禁止做 |
|------|------|--------|
| OMS | 用户可见订单、clientOrderId 幂等、受理编排 | 改订单簿、直接改余额跳过账本 |
| Matching | 簿内价格时间优先、tradeId/sequence | 改用户余额、写业务 Postgres 账本 |
| Ledger | 资金真相（复式分录） | 决定成交价 |

详见 [ARCH-009-trading-core-protocol](../architecture/ARCH-009-trading-core-protocol.md)。

---

## 4. 核心服务 / 模块职责

### 4.1 exchange-core（模块化单体 · 禁止跨模块直访 Repository）

| 模块/包 | 职责 | 代表代码 |
|---------|------|----------|
| `identity` | 注册/登录、JWT refresh、RBAC、TOTP MFA、API Key HMAC | `AuthService`, `ApiKeyService`, `MfaService` |
| `order` | OMS、状态机、`exchangeInfo`、盘前过滤、OCO 族 | `OrderService`, `PreTradeFilters`, `IcebergRules`, `SymbolCatalog` |
| `ledger` | 复式入账、reserve/release/settle、余额投影 | `LedgerService`, `Money` |
| `clearing` | 成交双边结算、手续费、trades 落库 | `ClearingService`, `ClearingFees` |
| `outbox` | TRADE_SETTLED 等出站事件 + inbox 幂等 | `OutboxService`, `InboxService` |
| `market` | ticker/tape/klines/bookTicker、公开 REST/WS；delist/open-symbol | `MarketDataService`, `DelistScheduleService`, `OpenSymbolListService` |
| `wallet` | capital 配置/充提历史、Convert、dust、Funding、Cloud-Mining | `CapitalConfigService`, `WithdrawApplyService`, `ConvertService` |
| `matching`（客户端） | 调撮合 HTTP（含 icebergQty） | `MatchingClient` |
| `ops` / reconciliation | 对账运行 | `ReconciliationService` |

### 4.2 matching-core（独立进程）

| 组件 | 职责 | 代表代码 |
|------|------|----------|
| `MatchingEngine` | 按 symbol 调度、持久化钩子 | `MatchingEngine.java` |
| `OrderBook` / `SymbolMatcher` / `BookOrder` | 价格-时间 FIFO、STP、iceberg 切片刷新 | `OrderBook.java` |
| `FileMatchingPersistence` | journal + snapshot + replay | `persistence/*` |
| `MatchingController` | Place/Cancel/depth/status HTTP | `MatchingController.java` |
| `EngineIdentity` | engineEpoch，避免 tradeId 重启碰撞 | `EngineIdentity.java` |

### 4.3 前端 / 适配

| 组件 | 职责 |
|------|------|
| `frontend/exchange-web` | 登录、下单、深度、成交、WS 失效刷新 |
| `integrations/binance-adapter` | Testnet 协议适配；**不**当本地撮合 |

---

## 5. 架构设计原理（面试可背的 10 条）

1. **资金与撮合分离**：撮合只产生数量/价格事实；钱只进账本。  
2. **先冻结后撮合**：失败拒绝不得留下冻结；过滤器在 reserve 之前。  
3. **复式 + 追加-only**：纠错用反向分录，禁止改历史。  
4. **幂等键贯穿**：clientOrderId、reserve key、`settle:trade:{tradeId}:*`、inbox。  
5. **单写者撮合**：每 symbol 逻辑单主；禁止双活写同一簿。  
6. **可恢复**：snapshot + journal replay；tradeId 含 engineEpoch。  
7. **Outbox**：清算事务内写 outbox；行情失败不回滚已结算资金。  
8. **Redis ≠ 钱、Kafka ≠ 事务**：消息投递与账本原子性解耦。  
9. **模式隔离**：LOCAL / TESTNET / MARKET_DATA 禁止串资金与订单。  
10. **真实托管默认关**：无主网签名、无私钥入库。

---

## 6. 核心业务链路

### 6.1 用户可见闭环

```text
注册/登录(JWT[+MFA]) / API Key HMAC
  → 模拟充值(ledger 入账) / 模拟提现
  → exchangeInfo（filters + Spot 能力标志）
  → 下单（LIMIT/MARKET/条件单/OCO 族/iceberg）
  → 盘前过滤 + 挂单上限 + 冻结(reserve)
  → 撮合（含 iceberg 可见切片）成交或挂簿
  → 清算(settle) + 订单状态推进 + Outbox
  → 行情投影 / 私有 WS executionReport
  → 撤单 / cancelReplace / openOrders → 解冻剩余
```

### 6.2 下单业务序列（LOCAL 现状）

```mermaid
sequenceDiagram
  participant U as User_or_Web
  participant O as OrderService
  participant F as Filters_Limits
  participant L as LedgerService
  participant M as MatchingClient
  participant C as ClearingService
  participant X as Outbox_Market

  U->>O: POST /api/v1/order
  O->>O: clientOrderId idempotent
  O->>F: PRICE LOT NOTIONAL PERCENT OpenOrderLimits Iceberg
  alt filter fail
    F-->>U: 4xx no reserve
  else pass
    O->>L: reserve
    O->>O: insert orders NEW
    O->>M: place HTTP icebergQty
    M-->>O: trades plus book state
    loop each trade
      O->>C: applyTrade
      C->>L: settleBuy settleSell
      C->>X: enqueue TRADE_SETTLED
    end
    O-->>U: ACK/RESULT/FULL
  end
```

### 6.3 对标币安公开能力映射（摘要）

| 币安公开概念 | 本仓库 |
|--------------|--------|
| `exchangeInfo` + filters + 能力标志 | `GET /api/v1/exchangeInfo`（至 M62：含 ICEBERG_PARTS / MAX_NUM_ICEBERG_ORDERS） |
| `POST /api/v3/order` + `newOrderRespType` | `POST /api/v1/order`（M51） |
| `icebergQty` | **M61** 撮合可见切片 + OMS 校验 |
| OCO / OTO / OTOCO / OPO / OPOCO | **M19 / M53 / M54 / M59 / M60** |
| `trailingDelta` | **M58** |
| depth / ticker / trades / klines / bookTicker | M6–M45 族 REST + WS |
| userDataStream | **M13** listenKey（单机） |
| API Key HMAC + IP + 限频 | **M9 / M14 / M52** |
| LIMIT IOC/FOK / MARKET / quoteOrderQty | **M10–M12 / M25** |
| STOP/TP LIMIT + MARKET | **M18 / M26** |
| `capital/config/getall` + depositDust/minConfirm / withdrawing / trading | **M74 / M95 / M97 / M99 / M112 / M117** |
| `deposit/hisrec` + credit-apply | **M73 / M89 / M94 / M99 / M107** |
| withdraw apply/cancel/quota + Fast Withdraw | **M83–M92** |
| Convert quote/limit/tradeFlow | **M80 / M81 / M93 / M124** |
| Cloud-Mining ledger | **M96** |
| delist-schedule / open-symbol-list | **M87 / M98** |

钱包/市场运营细表见 [03-SPOT-WALLET-AND-MARKET-OPS](03-SPOT-WALLET-AND-MARKET-OPS.md)。

---

## 7. 核心技术链路图

### 7.1 资金状态机（单笔订单）

```mermaid
stateDiagram-v2
  [*] --> Available
  Available --> Frozen: reserve_on_place
  Frozen --> Available: release_cancel_or_expire_or_full_fill_remainder
  Frozen --> SettledPartial: settle_trade_slice
  SettledPartial --> Frozen: remaining_still_reserved
  SettledPartial --> Available: release_remainder_when_FILLED
```

### 7.2 订单状态机（摘要）

```text
NEW → PARTIALLY_FILLED → FILLED
NEW / PARTIALLY_FILLED → CANCELED
NEW → EXPIRED (STP EXPIRE_TAKER)
非法迁移拒绝（ARCH-010）
```

### 7.3 撮合恢复链路

```mermaid
flowchart LR
  Boot[Matching_boot] --> Snap[Load_snapshot]
  Snap --> Replay[Replay_journal_after_seq]
  Replay --> Ready[Accept_Place_Cancel]
  Ready --> Journal[Append_journal]
  Journal --> SnapEvery[Periodic_snapshot]
```

### 7.4 行情 Outbox 链路

```text
Clearing 同事务 INSERT outbox(TRADE_SETTLED)
  → 进程内 relay
  → inbox 幂等
  → Market 投影 ticker/tape/kline
  → WS 订阅推送 / REST 查询
```

---

## 8. 核心技术难点（架构师必答）

| # | 难点 | 正确思路 | 本仓库落点 | 仍缺 |
|---|------|----------|------------|------|
| 1 | 不超卖 / 不超冻结 | 先 reserve 再撮合；成交只扣冻结 | `OrderService` + `LedgerService` | 账户级串行化证明 |
| 2 | 不重复结算 | tradeId 幂等；inbox | `ClearingService` 查 trades；inbox | Kafka 端到端证明 |
| 3 | 金额精度 | 禁止 float；BigDecimal + tick/step | `Money`, `PreTradeFilters` | 过滤器集基本齐；缺独立 risk |
| 4 | 撮合确定性 | 单写者 + journal 可重放 | file journal/snapshot | fsync/多活 fencing |
| 5 | 重启 tradeId 碰撞 | epoch 嵌入 tradeId | `engineEpoch` | 集群唯一分配 |
| 6 | 行情与资金解耦 | Outbox；行情挂了不清空成交 | M6 outbox | Kafka + 多消费者 |
| 7 | 自成交 | STP 策略 | EXPIRE_* + DECREMENT + EXPIRED_IN_MATCH（M31/M39/M68/M69） | TRANSFER/tradeGroupId；多实例证明 |
| 8 | 对账 | 分录平衡 vs 余额投影 | `ReconciliationService` | 定时告警 |
| 9 | 安全边界 | 托管独立域；默认禁用主网 | 模拟充值/提现；MFA+HMAC | secret KMS / HSM |
| 10 | 性能叙事 | 无压测不谈 QPS | ARCH-019 方法论 | 未跑基线 |

---

## 9. 核心交易：LIMIT 成交清算要点

**买方：** 冻结 quote（含 taker fee buffer）→ 成交扣 quote、入 base、扣 fee。  
**卖方：** 冻结 base → 成交扣 base、入 quote、扣 fee。  
**同一 DB 事务：** 双边 settle + trades 行 + 订单 executedQty/status + outbox。  
**全成后：** 释放剩余冻结，避免 stranded reservation。  
**手续费：** bps × notional，入收入科目（见 `ClearingFees`）。

---

## 10. 核心代码地图（面试可打开讲）

### 10.1 下单编排

- [`OrderService.place`](../../backend/exchange-core/src/main/java/com/exchange/core/order/service/OrderService.java)  
  幂等 → 账户 → `PreTradeFilters` → `reserve` → insert → `MatchingClient.place` → `applyTrade`

### 10.2 盘前过滤

- [`PreTradeFilters`](../../backend/exchange-core/src/main/java/com/exchange/core/order/filter/PreTradeFilters.java)  
- [`SymbolCatalog.exchangeInfo`](../../backend/exchange-core/src/main/java/com/exchange/core/order/service/SymbolCatalog.java)

### 10.3 账本

- [`LedgerService`](../../backend/exchange-core/src/main/java/com/exchange/core/ledger/service/LedgerService.java)  
- [`Money`](../../backend/exchange-core/src/main/java/com/exchange/core/ledger/Money.java)

### 10.4 清算

- [`ClearingService.applyTrade`](../../backend/exchange-core/src/main/java/com/exchange/core/clearing/ClearingService.java)

### 10.5 撮合

- [`OrderBook`](../../matching-engine/matching-core/src/main/java/com/exchange/matching/engine/OrderBook.java)  
- [`MatchingEngine`](../../matching-engine/matching-core/src/main/java/com/exchange/matching/engine/MatchingEngine.java)  
- [`FileMatchingPersistence`](../../matching-engine/matching-core/src/main/java/com/exchange/matching/persistence/FileMatchingPersistence.java)

### 10.6 行情

- [`MarketDataService`](../../backend/exchange-core/src/main/java/com/exchange/core/market/MarketDataService.java)  
- Outbox：`outbox` 包

### 10.7 前端真接口

- [`frontend/exchange-web/src/api/exchange.ts`](../../frontend/exchange-web/src/api/exchange.ts)  
- [`TradePage.tsx`](../../frontend/exchange-web/src/pages/TradePage.tsx)  
- [`useMarketWs.ts`](../../frontend/exchange-web/src/hooks/useMarketWs.ts)

---

## 11. 核心表（资金 / 订单 / 撮合）

| 域 | 表 | 角色 |
|----|-----|------|
| 账本 | `ledger_tx`, `ledger_entry`, `balances`, `reservations` | 资金权威；复式；冻结 |
| 订单 | `orders`, `order_lists`, `trades` | OMS 投影；成交事实落库 |
| 行情 | ticker/tape/kline 投影表 + outbox/inbox | 与清算解耦 |
| 钱包配置 | `capital_network_limits`, `capital_deposit_addresses`, `capital_deposit_arrivals` | 门槛/地址/待上账 |
| 市场运营 | `spot_delist_schedules`, `spot_open_schedules`, `symbols` | 开盘/下架闸门 |
| 撮合持久化 | matching journal + snapshot（文件） | 簿恢复；非资金权威 |

---

## 12. 里程碑与债务（口述现状）

已完成功能切片：**M0–M128**（交易主路径至 M62+；钱包/Convert/capital/子账户充值至 M128；asset tags M113；dust accountType M100；开盘/下架 M87/M98）。  
**未达生产准入（ARCH-020）。**  
下一 P1：secret KMS / 压测基线 / HA 演练；合约模拟延后；真实资金保持关闭。

详见 [PROJECT-STATUS](../../PROJECT-STATUS.md)。

---

## 13. 延伸阅读

- [Blueprint](../architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md)  
- [03 Spot 钱包与市场运营](03-SPOT-WALLET-AND-MARKET-OPS.md)  
- [ARCH-009 金融不变量](../architecture/ARCH-009-financial-invariants.md)  
- [ARCH-011 成交清算](../architecture/ARCH-011-trade-settlement.md)  
- [ARCH-012 幂等与投递](../architecture/ARCH-012-idempotency-and-event-delivery.md)  
- [ARCH-013 撮合恢复](../architecture/ARCH-013-matching-recovery-and-replay.md)  
- [ARCH-015 盘前风控](../architecture/ARCH-015-pre-trade-risk-control.md)  
- 外部：[Binance Spot API docs](https://github.com/binance/binance-spot-api-docs)  
