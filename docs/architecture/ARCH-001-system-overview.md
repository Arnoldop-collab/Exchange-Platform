# ARCH-001 系统总览

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-001 |
| 版本 | 0.2.0 |
| 状态 | Draft · 待审核 |
| 升级 | 生产级蓝图见 [PRODUCTION-ARCHITECTURE-BLUEPRINT](PRODUCTION-ARCHITECTURE-BLUEPRINT.md) |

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
    GW[exchange-gateway]
    CORE[exchange-core]
  end
  ME[matching-core]
  ADP[binance-adapter]
  subgraph Data
    PG[(PostgreSQL)]
    RD[(Redis)]
    KF[(Kafka)]
    CH[(ClickHouse)]
  end
  WEB --> GW --> CORE
  ADM --> GW
  WEB --> CORE
  CORE --> KF
  KF --> ME
  ME --> KF
  CORE --> PG
  CORE --> RD
  ME --> PG
  ADP -.-> CORE
  CORE --> CH
```

## 5. 组件职责

| 组件 | 职责 |
|------|------|
| exchange-gateway | 鉴权、限流、路由、OpenAPI 聚合（可先与 core 同栈简化） |
| exchange-core | 账户/订单/资产/账本/清算/行情/风控/管理 |
| matching-core | 订单簿、撮合、快照、事件日志 |
| binance-adapter | Testnet REST/WS 协议适配 |
| PostgreSQL | 业务 + 账本权威 |
| Redis | 会话、行情快照、限流 |
| Kafka | 命令/事件传输 |
| ClickHouse | 后期行情/成交分析 |

## 6. 技术选型

见项目 README 与 ADR-002/003/007/008。

## 7. 关键数据流（下单）

```mermaid
sequenceDiagram
  participant U as User
  participant GW as Gateway
  participant C as Core
  participant K as Kafka
  participant M as Matcher
  U->>GW: POST /orders
  GW->>C: place
  C->>C: risk + reserve
  C->>K: OrderCommand
  K->>M: consume
  M->>K: TradeEvent
  K->>C: clear + project
  C-->>U: order view
```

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
