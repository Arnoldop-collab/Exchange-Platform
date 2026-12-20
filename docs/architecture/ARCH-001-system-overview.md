# ARCH-001 系统总览

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-001 |
| 版本 | 0.3.1 |
| 状态 | Draft · 待审核 |
| 更新日期 | 2026-12-19 |
| 升级 | 生产级蓝图见 [PRODUCTION-ARCHITECTURE-BLUEPRINT](PRODUCTION-ARCHITECTURE-BLUEPRINT.md) |
| 面试手册 | [docs/interview/01-EXCHANGE-CORE-ARCHITECTURE.md](../interview/01-EXCHANGE-CORE-ARCHITECTURE.md) |
| 钱包切片 | [docs/interview/03-SPOT-WALLET-AND-MARKET-OPS.md](../interview/03-SPOT-WALLET-AND-MARKET-OPS.md)（M73–M126 capital/dust/Convert/convert-transfer/convertible-coins/开盘下架/asset tags） |

---

## 1. 设计背景

建设 **Production-Grade Digital Asset Exchange**：对标公开可验证的币安产品行为与行业工程标准。第一版采用**模块化单体 + 独立撮合进程 + 事件驱动**，避免过早微服务化。不声称复刻币安内部实现或同等生产性能。

## 2. 业务目标

本地可验证：注册 → 模拟资金 → 下单 → 冻结 → 撮合 → 清算 → 账本 → 行情推送；并预留 Testnet Adapter 与公开行情模式。功能演示通过不等于生产准入（ARCH-020）。

## 3. 架构原则

1. 账本与普通业务关注点分离；账本为资金权威。
2. 撮合与 Spring 业务进程隔离；每交易对逻辑单写者。
3. 行情不阻塞撮合链路。
4. 订单/成交/账务幂等。
5. 金额仅用 Decimal/BigDecimal。
6. 明确状态机；事件可追溯可审计。
7. Redis ≠ 资金真相；Kafka ≠ 资金原子事务。
8. 禁止同一交易分区双主撮合。
9. 外部交易所仅经 Adapter，数据隔离。
10. 真实提现/私钥默认禁用。

## 4. 逻辑架构

```mermaid
flowchart TB
  subgraph FE[Frontend]
    WEB[exchange-web]
    ADM[exchange-admin]
  end
  subgraph BE[Backend]
    CORE[exchange-core Modular Monolith]
  end
  ME[matching-core SingleWriter]
  ADP[binance-adapter]
  subgraph Data
    PG[(PostgreSQL Authority)]
    RD[(Redis NonAuthority)]
    KF[[Kafka Target]]
    CH[(ClickHouse Later)]
  end
  WEB --> CORE
  ADM --> CORE
  CORE -->|"Place/Cancel HTTP now"| ME
  ME -->|"MatchResult sync now"| CORE
  CORE --> PG
  CORE -.-> RD
  CORE -.-> KF
  ME -.-> KF
  ADP -.-> CORE
  CORE -.-> CH
```

**LOCAL 现状：** OMS ↔ Matching 为同步 HTTP（`:18091` ↔ `:18092`）；生产目标为 Kafka 分区单写者 + TradeEvent 消费。见蓝图与面试手册。

## 5. 组件职责

| 组件 | 职责 |
|------|------|
| exchange-core | identity / OMS / ledger / clearing / market / reconciliation / rate-limit（模块化单体） |
| matching-core | 内存订单簿、价格-时间优先、iceberg 可见切片、journal/snapshot |
| exchange-web / exchange-admin | 现货交易 UI / 运营审计 UI |
| binance-adapter | Testnet REST/WS；**不**当本地撮合 |
| PostgreSQL | 业务 + 账本权威（Flyway） |
| Redis | 限流/会话目标位；**禁止**作资金权威 |
| Kafka | 目标命令/事件总线（Compose 已备；LOCAL 多用 HTTP + Outbox relay） |
| ClickHouse | 后期行情/成交分析 |

## 6. 核心技术栈（本仓库）

| 层 | 选型 | ADR / 说明 |
|----|------|------------|
| 语言运行时 | Java 21 | [ADR-002](../adr/ADR-002-java-stack.md) |
| 业务框架 | Spring Boot 3.3、Spring Security、JDBC/MyBatis-Plus | 模块化单体 [ADR-001](../adr/ADR-001-modular-monolith.md) |
| 撮合 | 独立 Spring Boot JAR、内存簿 + 文件 journal | [ADR-004](../adr/ADR-004-matching-engine-process.md) |
| 资金库 | PostgreSQL + Flyway；金额仅 BigDecimal | [ADR-005](../adr/ADR-005-ledger-model.md)、[ADR-007](../adr/ADR-007-database-choice.md) |
| 前端 | React 19 + TypeScript + Vite + Ant Design + TanStack Query | [ADR-003](../adr/ADR-003-react-frontend.md) |
| 消息（目标） | Kafka | [ADR-006](../adr/ADR-006-kafka-events.md) |
| 本地基建 | Docker Compose（PG/Redis/Kafka/Prometheus） | [ADR-008](../adr/ADR-008-docker-local.md) |
| 外部适配 | binance-adapter（Testnet） | [ADR-009](../adr/ADR-009-exchange-adapter.md)、[ADR-010](../adr/ADR-010-sim-vs-real-isolation.md) |

**端口：** web `5173` · admin `5174` · core `18091` · matching `18092` · Redis `16379` · Postgres `5432`

## 7. 关键数据流（下单 · LOCAL 现状）

```mermaid
sequenceDiagram
  participant U as User_or_Web
  participant C as exchange-core
  participant M as matching-core
  participant PG as PostgreSQL
  U->>C: POST /api/v1/order
  C->>C: filters OpenOrderLimits IcebergRules
  C->>PG: reserve + insert order
  C->>M: Place HTTP
  M-->>C: trades + book state
  C->>PG: applyTrade settle + outbox
  C-->>U: ACK/RESULT/FULL
```

生产目标序列仍为：`OrderCommand → Kafka → Matcher → TradeEvent → Clearing`（见蓝图）。

## 8. 异常处理

- 下游超时：命令可查询；不重复冻结。
- 撮合恢复：Snapshot + Replay 后继续消费。
- 分区双活检测：启动锁 / fencing token（设计预留）。

## 9. 可用性

- 业务 core 可多实例（无状态接入 + DB）。
- 撮合按 symbol 分区单活。
- 依赖健康检查与 Compose 重启策略。

## 10. 安全设计

- JWT + RBAC；密钥环境变量；无真实密钥入库。
- 管理操作审计。

## 11. 技术风险

过早拆服务、资金协议不一致、Testnet 数据误入本地账本。

## 12. 验收标准

- [ ] 架构图与目录一致
- [ ] 三种模式隔离写明
- [ ] M0 骨架可启动健康检查
