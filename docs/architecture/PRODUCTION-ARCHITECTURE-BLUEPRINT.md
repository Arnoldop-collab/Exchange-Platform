# Exchange Production Architecture Blueprint

| 属性 | 值 |
|------|-----|
| 文档 | Production Architecture Blueprint |
| 版本 | 1.1.0 |
| 状态 | Draft · 待人工架构评审 |
| 更新日期 | 2026-12-17 |
| 定位 | Production-Grade Digital Asset Exchange（对标公开可验证能力，不声称复刻币安内部系统） |

---

## 0. 边界声明（强制）

本平台可对标：

- Binance Spot **公开** REST / WebSocket / 错误码 / 过滤器 / 权限模型行为
- 行业复式账本、幂等、Outbox、灾备与 OWASP ASVS 实践
- CMTA 等公开托管标准中的密钥生命周期原则

本平台 **不得声称**：

- 复刻币安内部撮合、容量规划、未公开风控或灾备细节
- 已达到币安真实生产同等性能或同等资金规模承载能力
- 可立即托管真实用户资金上线

**生产导向 ≠ 已获许可承载真实资金。** 真实资金上线另需独立安全审计、密钥托管、运营控制与合规审查。

---

## 1. 六个质量维度

| 维度 | 生产级要求 | 当前状态（2026-12-17） | 下一门槛 |
|------|------------|------------------------|----------|
| 交易正确性 | 订单/撮合/成交/清算/账务一致 | Spot 切片至 M62（含 STP/OCO 族/iceberg）；文件级 journal | ARCH-013 fsync/多活证明 |
| 资金安全 | 复式记账、冻结、审计、对账 | 账本+结算+幂等+对账 API；缺定时告警/冲正工具 | ARCH-009/011 |
| 高并发 | 分区撮合、行情读写分离 | 单进程内存簿；无压测基线 | ARCH-019 |
| 高可用 | RPO/RTO、演练、降级 | 文档初稿；未故障演练 | ARCH-017 |
| 安全 | MFA、API Key、密钥隔离 | JWT+refresh、TOTP、HMAC、IP 白名单；缺 secret KMS/托管域 | ARCH-014/016 |
| 工程质量 | 门禁、监控、灰度 | 里程碑单测+冒烟；无正式 CI/K8s 灰度 | ARCH-018/020 |

功能演示通过 **不等于** production-ready。

---

## 2. 目标逻辑架构

```text
Client: Web / Admin / REST / WS / (FIX later)
        │
   API Gateway + AuthN/Z + RateLimit + WAF(later)
        │
   ┌────┴────┐
   │ exchange-core (modular monolith) │
   │  identity · oms · ledger · clearing · risk · market │
   └────┬────┘
        │ commands/events (HTTP now → Kafka+Outbox target)
   ┌────┴────┐
   │ matching-engine (single-writer / symbol partition) │
   └────┬────┘
        │ trade/book events
   market-data pipeline → Redis snapshot → WS / ClickHouse

 Independent custody domain (NOT ordinary CRUD):
   Signing / HSM-MPC / Withdrawal approval / Chain monitor
   (DISABLED by default; LOCAL uses simulate deposit only)
```

**原则：** 复杂度在资金与状态一致性，不在微服务数量。初期保持模块化单体 + 独立撮合。

---

## 3. 五个必须评审通过的核心问题

### Q1. 资金账务模型是否可靠？

**设计答案（目标态）：**

- PostgreSQL 为资金权威；余额为投影；Redis 禁止作权威
- 复式分录：每笔 `ledger_tx` Σdebit = Σcredit
- 分录追加-only；纠错仅反向分录
- Available / Frozen；下单 `reserve`、成交 `settle`、撤单/全成剩余 `release`
- 幂等键：`reserve:*` / `settle:trade:{tradeId}:buy|sell` / `release:*`
- 数学不变量见 [ARCH-009-financial-invariants](ARCH-009-financial-invariants.md)

**现状差距：**

- 已实现：复式入账、冻结/结算/手续费、买卖双边 settle、全成释放剩余冻结
- 缺失：定时对账作业、冲正运营 API、账户级乐观锁/串行化证明、跨日试算平衡报表

**评审门槛：** 不变量自动化测试 + 对账报告可生成 + 人工抽检样例通过。

### Q2. 订单与撮合协议是否完整？

**设计答案：**

- 权威分工：OMS 投影 / Matching 簿内结果 / Ledger 资金真相  
  见既有 [ARCH-009-trading-core-protocol](ARCH-009-trading-core-protocol.md)
- 状态机：NEW → PARTIALLY_FILLED → FILLED / CANCELED / REJECTED / EXPIRED  
  见 [ARCH-010-order-state-machine](ARCH-010-order-state-machine.md)
- 结算协议：同一 DB 事务内 settle + 订单推进 + trades 落库  
  见 [ARCH-011-trade-settlement](ARCH-011-trade-settlement.md)
- API 行为对标 Binance Spot 公开字段（`myTrades`、`timeInForce`、`cummulativeQuoteQty` 等）

**现状差距：**

- 已实现：LIMIT+GTC、clientOrderId 幂等、HTTP 撮合调用、成交清算、myTrades
- 缺失：MARKET/IOC/FOK、Kafka 命令总线、Outbox、STP、过滤器全集（LOT_SIZE 等）

**评审门槛：** 协议三方（OMS×Match×Ledger）状态转换表签字 + 非法迁移测试。

### Q3. 撮合引擎故障后能否恢复？

**设计答案：**

- 每 symbol 单写者；输入有序；输出 `sequenceId` 单调
- Durable journal + 周期 snapshot；崩溃后 snapshot+journal 重放
- 命令幂等（orderId）；禁止静默丢单
- 见 [ARCH-013-matching-recovery-and-replay](ARCH-013-matching-recovery-and-replay.md)

**现状差距：**

- 已实现：内存价格-时间优先簿、HTTP place/cancel
- 缺失：journal、snapshot、replay 测试、进程 failover、与 OMS 的恢复对账

**评审门槛：** 杀进程后重放结果与杀前一致（确定性黄金文件测试）。

### Q4. 如何避免交易与资金数据不一致？

**设计答案：**

- 清算在 Core DB 事务内：ledger settle + order fill + trade insert
- 跨进程：Matching → Core 采用至少一次投递 + 按 `tradeId` 幂等；目标态 Outbox
- 禁止“先改余额再记分录”
- 对账：orders.executedQty ↔ Σtrades.qty；balances ↔ ledger 投影；reservations 闭环
- 见 [ARCH-012-idempotency-and-event-delivery](ARCH-012-idempotency-and-event-delivery.md)

**现状差距：**

- 同库事务清算已具备；Matching 仍为同步 HTTP，无 Outbox/Kafka 消费证明
- 无自动化对账任务

**评审门槛：** 重复投递、进程崩溃注入下无双记账/无超卖。

### Q5. 钱包及密钥安全是否满足真实交易平台基本要求？

**设计答案：**

- 托管为独立安全域：热/温/冷、HSM 或 MPC、提现审批、地址白名单
- 私钥永不进业务库与 git；真实签名默认关闭
- 见 [ARCH-014-wallet-and-key-management](ARCH-014-wallet-and-key-management.md)、[ARCH-016-security-threat-model](ARCH-016-security-threat-model.md)

**现状差距：**

- 仅 `simulateDeposit`；无链上充提、无签名服务、无 MFA/API Key 签名

**评审门槛：** 威胁模型评审通过 + 真实签名路径保持 disabled + 模拟路径审计日志完整。

---

## 4. 与币安公开能力的对标策略

| 能力域 | 对标来源 | 本平台策略 |
|--------|----------|------------|
| 现货订单/成交 REST | binance-spot-api-docs | 字段与错误语义对齐；路径可提供兼容别名 |
| 用户数据流 / 行情 WS | 公开 stream 文档 | M6 起实现；来源字段 LOCAL/TESTNET/PUBLIC |
| 过滤器与精度 | exchangeInfo filters | symbols 表扩展；下单前强制校验 |
| API 权限 | API key permissions | 后续 API Key + scope；当前 JWT |
| FIX | 公开 FIX 文档 | 远期；非当前关键路径 |

---

## 5. 人工架构评审清单（本蓝图出口）

在继续大规模功能开发前，请人工确认：

- [ ] Q1–Q5 答案可接受，差距排期明确
- [ ] ARCH-009～020 初稿已读，无致命矛盾
- [ ] 生产级 Cursor Rules 已生效
- [ ] 同意：**未通过生产准入门禁前，不得宣称 production-ready 或接入真实资金**

评审通过后，按 [DEVELOPMENT-PLAN](../development/DEVELOPMENT-PLAN.md) 的生产门禁推进；优先偿还撮合恢复、对账、Outbox、安全基线债务，再扩展行情/前端。
