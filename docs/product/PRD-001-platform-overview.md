# PRD-001 平台总览（Platform Overview）

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-001 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |
| 阶段 | M1 产品与架构 |
| 受众 | 产品、架构、研发、测试、运维 |

---

## 1. 业务目标

建设 **Exchange Platform**：一套开源资料驱动的数字资产交易所学习与研究平台，参考公开交易产品体验与行业规范，实现可验证的现货交易闭环（下单 → 冻结 → 撮合 → 清算 → 账本 → 行情推送），并预留合约、风控、钱包测试网与 Kubernetes 演进能力。

### 1.1 成功标准（平台级）

1. 用户可注册登录，获得模拟资产，完成现货买卖并看到真实余额变化。
2. 撮合、账本、行情三者解耦；资金以复式账本为权威，不以 Redis/Kafka 作为资金真相源。
3. 本地 Docker Compose 一键拉起核心依赖与服务，端到端可演示。
4. 双交易模式（本地模拟 / Binance Testnet 适配）数据严格隔离。
5. 不宣称掌握任何交易所内部源码；不复制专有品牌资产；第一阶段仅模拟资金。

### 1.2 非目标（明确不做）

- 真实客户资金托管与主网提现（默认禁用）。
- 一次性微服务拆分（第一版：模块化单体 + 独立撮合进程）。
- 无性能数据前提下的 Rust 撮合重写。
- 复制 Binance 商标、Logo、专有视觉资产。

---

## 2. 产品范围与里程碑映射

| 里程碑 | 成果 | 对应 PRD |
|--------|------|----------|
| M1 | 产品文档与架构设计 | 全部 PRD/ARCH |
| M2 | 基础工程与用户系统 | PRD-002, PRD-009 |
| M3 | 现货订单与撮合 | PRD-003, PRD-004 |
| M4 | 资金账本与清算 | PRD-005 |
| M5 | 行情与交易终端 | PRD-006 |
| M6 | 钱包模拟 | PRD-005 |
| M7 | 合约模拟 | PRD-007 |
| M8 | 风控与管理后台 | PRD-008, PRD-009 |
| M9 | 性能与安全 | 测试/安全文档 |
| M10 | Kubernetes 部署 | ARCH-007/008 |

**第一版建议范围（M1–M5 优先）**：现货撮合、账本、行情、钱包模拟、基础后台；合约与高性能撮合延后。

---

## 3. 双交易模式

```mermaid
flowchart LR
  UI[交易终端 / Admin]
  API[统一 Exchange API]
  Adapter[Exchange Adapter 接口]
  Local[模式 A: Local Simulated]
  Testnet[模式 B: Binance Testnet]

  UI --> API --> Adapter
  Adapter --> Local
  Adapter --> Testnet

  Local --> ME[本地撮合引擎]
  Local --> Ledger[本地账本]
  Testnet --> BN[Binance Spot Testnet API]
```

| 维度 | 模式 A 本地模拟 | 模式 B Testnet |
|------|-----------------|----------------|
| 订单/成交/资产 | 本地库与账本 | 仅作适配器镜像，独立存储命名空间 |
| 撮合 | 自研 Matching Engine | 外部撮合 |
| 密钥 | 不需要链上密钥 | Testnet API Key，不入库不进 Git |
| 用途 | 学习核心交易逻辑 | 验证签名、REST/WS 适配 |

**硬约束**：两套订单、资产、成交 ID 空间与数据表前缀/租户隔离，禁止跨模式合并对账。

---

## 4. 角色与用例总览

| 角色 | 主要用例 |
|------|----------|
| 访客 | 浏览公开行情、注册 |
| 普通用户 | 登录、模拟充值、现货交易、资产查看 |
| API 用户 | API Key、程序化下单（后期） |
| 运营管理员 | 用户/交易对/手续费/风控规则 |
| 风控专员 | 规则配置、异常审计 |
| 系统管理员 | 部署参数、审计、监控 |

---

## 5. 核心业务流程图（端到端现货）

```mermaid
sequenceDiagram
  participant U as User
  participant GW as Gateway
  participant OMS as Order Service
  participant Risk as Risk
  participant Asset as Asset/Ledger
  participant ME as Matching Engine
  participant Clr as Clearing
  participant MD as Market Data

  U->>GW: 提交订单
  GW->>OMS: 校验 + 幂等
  OMS->>Risk: 盘前风控
  Risk-->>OMS: Pass/Reject
  OMS->>Asset: 预冻结余额
  Asset-->>OMS: Reservation OK
  OMS->>ME: 入队订单事件
  ME->>ME: 撮合
  ME->>Clr: 成交事件
  Clr->>Asset: 复式记账结算
  ME->>MD: 行情事件（异步）
  MD-->>U: WebSocket 推送
  OMS-->>U: 订单/成交状态
```

---

## 6. 系统交互（逻辑架构）

详见 [ARCH-001](../architecture/ARCH-001-system-overview.md)。平台逻辑分层：

1. **体验层**：exchange-web / exchange-admin  
2. **接入层**：Gateway（鉴权、限流、路由）  
3. **业务域**：Account / Order / Asset / Wallet / Market / Risk / Clearing  
4. **交易核心**：Matching Engine（独立进程）  
5. **基础设施**：PostgreSQL / Redis / Kafka /（后期 ClickHouse）  

---

## 7. 数据与精度原则

- 金额、数量、价格一律 `DECIMAL` / `BigDecimal`，禁止 `float`/`double` 资金计算。
- 每个交易对独立 `price_scale` / `qty_scale` / `min_notional`。
- 账本借贷必须平衡；余额为账本投影。
- 所有下单、撤单、结算、充提具备幂等键。

---

## 8. 异常场景（平台级）

| 场景 | 预期行为 |
|------|----------|
| 余额不足 | 拒绝下单，不产生冻结 |
| 重复提交同一 clientOrderId | 返回原订单，不二次冻结 |
| 撮合进程宕机 | 从 Snapshot + Event Log 恢复；下游不接受未确认成交 |
| Kafka 重复消费 | 幂等键去重，账本不重复结算 |
| 行情服务故障 | 不影响撮合与账本正确性 |
| Testnet Key 泄露 | 仅影响测试网；本地模拟不受影响；立即轮换 |

---

## 9. 验收标准

- [ ] 文档集齐全且通过人工评审（本阶段）
- [ ] 本地工程初始化方案与目录约定确认
- [ ] 双模式隔离策略书面确认
- [ ] M1–M5 范围与排期确认
- [ ] 关键技术假设清单已评审（见下文）

---

## 10. 尚未确定的业务假设

1. 默认计价资产与首发交易对：假设 `BTCUSDT`、`ETHUSDT`，计价币 `USDT`。
2. 新用户模拟赠送：假设 `10,000 USDT` + 少量 BTC/ETH（可配置）。
3. 手续费：假设现货 Maker `0.10%` / Taker `0.10%`，记入平台手续费账户。
4. KYC：第一阶段仅邮箱注册 + 可选人工标记，不做真实证件核验。
5. 时区：系统统一 UTC 存储，前端按用户时区展示。
6. 多租户：第一阶段单租户（单交易所实例）。

---

## 11. 技术风险

| 风险 | 影响 | 缓解 |
|------|------|------|
| 过早微服务化 | 交付缓慢、联调成本高 | 模块化单体 + 清晰包边界 |
| 撮合与业务共库共进程 | 故障扩散 | 独立进程、独立写入模型 |
| Redis 误作资金权威 | 资金不一致 | 架构原则明文禁止 |
| UI 假数据冒充成交 | 验收失真 | 纪律：禁止 Mock 冒充真实交易 |
| 版权/商标风险 | 合规问题 | 自有品牌名与 UI，仅参考公开交互模式 |

---

## 12. 参考资料（用途限定）

| 资料 | 用途 | 非用途 |
|------|------|--------|
| Binance Spot API Docs | 接口风格、字段语义参考 | 非内部架构复制 |
| Binance Spot Testnet | 适配器联调 | 非本地撮合实现 |
| TradingView Lightweight Charts | K 线组件 | 非完整终端 |
| CCXT / Hummingbot | 适配器与做市参考 | 非交易所核心 |
| Kafka / PostgreSQL 官方文档 | 基础设施正确用法 | — |

---

## 13. 本地工程扫描结论（执行日）

| 检查项 | 结果 |
|--------|------|
| 项目路径 | `D:\Exchange-Platform` |
| 是否为空 | 是（仅 `.cursor` 会话元数据） |
| 前端 | 无 |
| 后端 | 无 |
| 数据库/Docker | 无 |
| Git | 未初始化 |
| 设计文档 | 本阶段新建 |

**初始化建议**：全新创建 React + Java 21 工程；第一阶段范围 = **仅文档（本阶段）→ 审核后 M2 起编码**。详见 [DEVELOPMENT-PLAN](../development/DEVELOPMENT-PLAN.md)。
