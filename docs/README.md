# Exchange Platform 文档索引

## 生产级入口（优先阅读）

- [**Production Architecture Blueprint**](architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md) — 五问评审与质量维度  
- [**PROJECT-STATUS**](../PROJECT-STATUS.md) — 功能 vs 生产门禁  
- [ARCH-020 生产准入](architecture/ARCH-020-production-readiness.md)
- [**面试/架构知识库**](interview/README.md) — 核心架构手册 + 架构师/研发负责人题库

## 产品

- [PRD-001 平台总览](product/PRD-001-platform-overview.md)
- [PRD-002 用户中心](product/PRD-002-user-center.md)
- [PRD-003 现货交易](product/PRD-003-spot-trading.md)
- [PRD-004 订单管理](product/PRD-004-order-management.md)
- [PRD-005 资产账本钱包](product/PRD-005-wallet-assets.md)
- [PRD-006 行情](product/PRD-006-market-data.md)
- [PRD-007 合约模拟](product/PRD-007-futures.md)
- [PRD-008 风控](product/PRD-008-risk-control.md)
- [PRD-009 管理后台](product/PRD-009-admin.md)
- [产品业务地图](product/PRODUCT-MAP.md)

## 架构（基础）

- [ARCH-001 系统总览](architecture/ARCH-001-system-overview.md)
- [ARCH-002 领域边界](architecture/ARCH-002-domain-boundaries.md)
- [ARCH-003 撮合引擎](architecture/ARCH-003-matching-engine.md)
- [ARCH-004 账本](architecture/ARCH-004-ledger.md)
- [ARCH-005 行情](architecture/ARCH-005-market-data.md)
- [ARCH-006 钱包安全](architecture/ARCH-006-wallet-security.md)
- [ARCH-007 部署](architecture/ARCH-007-deployment.md)
- [ARCH-008 灾备](architecture/ARCH-008-disaster-recovery.md)
- [ARCH-009 交易核心协议](architecture/ARCH-009-trading-core-protocol.md)

## 架构（生产级专题）

- [ARCH-009 金融不变量](architecture/ARCH-009-financial-invariants.md)
- [ARCH-010 订单状态机](architecture/ARCH-010-order-state-machine.md)
- [ARCH-011 成交清算](architecture/ARCH-011-trade-settlement.md)
- [ARCH-012 幂等与事件投递](architecture/ARCH-012-idempotency-and-event-delivery.md)
- [ARCH-013 撮合恢复与重放](architecture/ARCH-013-matching-recovery-and-replay.md)
- [ARCH-014 钱包与密钥](architecture/ARCH-014-wallet-and-key-management.md)
- [ARCH-015 盘前风控](architecture/ARCH-015-pre-trade-risk-control.md)
- [ARCH-016 安全威胁模型](architecture/ARCH-016-security-threat-model.md)
- [ARCH-017 高可用与灾备](architecture/ARCH-017-high-availability-and-disaster-recovery.md)
- [ARCH-018 可观测性与 SLO](architecture/ARCH-018-observability-and-slo.md)
- [ARCH-019 性能基准](architecture/ARCH-019-performance-benchmarking.md)
- [ARCH-020 生产准入](architecture/ARCH-020-production-readiness.md)

## ADR

见 [`adr/`](adr/)：ADR-001 ~ ADR-010

## 开发

- [环境检查](development/ENVIRONMENT-CHECK.md)
- [初始化方案](development/INIT-PLAN.md)
- [开发计划](development/DEVELOPMENT-PLAN.md)
- [测试策略](development/TEST-STRATEGY.md)
- [编码规范](development/CODING-STANDARDS.md)
- [验收记录](development/)（M0…M10-ACCEPTANCE）

## 参考基准（外部）

- [Binance Spot API docs](https://github.com/binance/binance-spot-api-docs)
- [OWASP ASVS](https://asvs.owasp.org/)
- [CMTA Digital Assets Custody Standard](https://cmta.ch/standards/digital-assets-custody-standard)
