# 交易所面试题库 · 架构师 / 研发负责人

| 属性 | 值 |
|------|-----|
| 版本 | 1.0.0 |
| 日期 | 2026-12-16 |
| 用法 | 先闭卷口述 → 对照「参考答」→ 用「追问」加压 |
| 边界 | 答案对齐公开行业实践 + 本仓库；**勿背诵币安内部传闻** |

评分建议：概念正确 40% · 边界意识（权威/幂等/失败语义）40% · 与本仓/生产差距诚实度 20%。

---

## A. 角色画像与开场

### A1. 你如何定义「生产级交易所」而不是 Demo？

**参考答：**  
六个维度都要可验证：交易正确性、资金安全、高并发证据、高可用演练、安全基线、工程质量门禁。功能 E2E 通 ≠ production-ready。真实资金另需托管域与合规。

**追问：** 你们仓库哪一条已经关闭？哪一条红灯？  
→ 对照 PROJECT-STATUS：journal/对账 API/Outbox 局部关闭；压测/MFA/托管仍红。

### A2. 架构师 vs 研发负责人在交易所项目里怎么分工？

**参考答：**  
- 架构师：锁定账本/订单/撮合/清算**协议**、权威边界、ADR、生产债务优先级。  
- 研发负责人：垂直切片交付、测试证据、里程碑验收、不让「改协议」无评审溜走。  
资金不变量变更必须人工架构评审，AI/业务不得私自「修平」不平衡。

---

## B. 系统架构与边界

### B1. 画一下现货核心链路组件，并标明权威。

**参考答：**  
Client → Auth → OMS（订单投影）→ Ledger（钱）→ Matching（簿）→ Clearing（编排 settle）→ Market（投影）。  
Matching **绝不**直接改余额；Redis **不是**资金权威。

**追问：** 为什么撮合要独立进程？  
→ 单写者、低延迟、故障域隔离、恢复模型与业务 DB 事务解耦。

### B2. 模块化单体和微服务怎么选？

**参考答：**  
初期复杂度在**一致性协议**不在服务个数。本仓选模块化单体 + 独立撮合：模块禁直访他方 Repository，经应用服务/事件通信。无 ADR 不拆新微服务。

### B3. LOCAL / TESTNET / MARKET_DATA 为何必须隔离？

**参考答：**  
防止 Testnet 成交或外部行情污染本地账本与订单；模式字段与账户 `mode` 强制隔离，禁止跨模式混用余额。

---

## C. 账本与资金安全

### C1. 为什么余额不能只做一行 UPDATE？

**参考答：**  
需要审计追溯与对账。采用复式分录：每笔 ledger_tx 借贷平衡；余额是投影。纠错用反向分录，禁止改历史。

### C2. Available / Frozen 语义？

**参考答：**  
下单 reserve：Available↓ Frozen↑；成交 settle：从冻结扣并划转对手资产；撤单/到期 release：Frozen→Available。全成后必须释放剩余冻结，避免 stranded。

### C3. 设计三条资金幂等键。

**参考答示例：**  
- `order-reserve:{accountId}:{clientOrderId}`  
- `settle:trade:{tradeId}:buy` / `:sell`  
- `order-release:{orderId}`  
重复请求返回同一业务结果，不重复加减钱。

### C4. Redis 能不能做余额权威？Kafka 能否当转账事务？

**参考答：**  
都不能。Redis 掉数据/双写漂移不可接受；Kafka 至多 at-least-once，跨 DB 无全局 exactly-once，必须 Outbox + 幂等消费者 + 对账。

### C5. 对账查什么？

**参考答：**  
分录借贷合计、余额投影一致性、冻结与未完成订单 reservation、成交 settle 是否遗漏/重复。本仓有 `ReconciliationService` API；缺定时调度与告警。

---

## D. 订单 · 过滤器 · 对标币安公开 API

### D1. 盘前过滤器顺序为何重要？

**参考答：**  
ARCH-015：认证 → 交易对状态 → PRICE/LOT/MIN_NOTIONAL → 余额可冻 → 限频/STP 钩子。过滤器失败必须在 reserve 前，否则制造脏冻结。

### D2. tickSize / stepSize 能否四舍五入后通过？

**参考答：**  
生产语义应对齐公开过滤器：**拒绝**不合格精度，禁止静默 HALF_UP「抹成合法」。本仓 M8 `PreTradeFilters` 即此策略。

### D3. `exchangeInfo` 解决什么产品问题？

**参考答：**  
客户端与做市商拉取交易规则（filters、精度、状态），与下单校验同源，避免前后端规则分裂。对标币安公开 `exchangeInfo`。

### D4. clientOrderId 与 orderId 区别？

**参考答：**  
clientOrderId：客户端幂等键；orderId：交易所分配。重试同一 clientOrderId 应返回同一订单，不重复冻结。

### D5. IOC / FOK / MARKET 相对 GTC 的清算差异？（概念题）

**参考答：**  
IOC：能成交多少算多少，剩余取消并释放冻结。FOK：不能全成则整单取消。MARKET：无价格或保护价，过滤器与冻结名义不同。本仓目前仅 LIMIT+GTC，面试应主动说缺口。

---

## E. 撮合引擎

### E1. 价格时间优先如何实现？

**参考答：**  
卖盘低价优先、买盘高价优先；同价 FIFO 队列。本仓 `OrderBook` 内存结构；单测覆盖。

### E2. 为什么需要 journal + snapshot？

**参考答：**  
崩溃后从快照加载，再重放之后 journal，得到确定性簿状态。无 journal 则无法证明恢复正确。本仓文件级 LOCAL 已落地；缺 fsync/多活 fencing 证明。

### E3. tradeId 重启碰撞怎么防？

**参考答：**  
tradeId 纳入 `engineEpoch`（或全局唯一分配器），避免 `symbol-seq` 重启从 0 与 DB 已有成交冲突。本仓已做。

### E4. STP（自成交预防）常见策略？

**参考答：**  
EXPIRE_TAKER / EXPIRE_MAKER / EXPIRE_BOTH 等。本仓默认 EXPIRE_TAKER。要点：过期订单要走状态机并释放冻结。

### E5. 撮合能否写用户余额表？

**参考答：**  
不能。只输出 Trade/Book 事件；Clearing+Ledger 负责钱。否则权威分裂、无法单边对账。

---

## F. 清算 · 成交 · 行情

### F1. 一笔 Trade 清算事务里有哪些步骤？

**参考答：**  
幂等检查 tradeId → 锁定买卖订单 → 计算 quote/fee → settleBuy + settleSell → 写 trades → 推进 executedQty/状态 → 必要时 release 剩余 → 写 outbox。失败整单回滚。

### F2. 为什么行情用 Outbox 而不是清算里直接推 WS？

**参考答：**  
推送失败不应回滚已结算资金；Outbox 保证「至少投递一次」，消费者幂等。本仓进程内 relay；目标 Kafka。

### F3. 深度数据权威在哪？

**参考答：**  
实时簿在撮合内存；对外 depth 可经撮合查询或投影。注意与成交行情最终一致的延迟窗口，产品上要诚实。

---

## G. 一致性 · 故障 · 投递

### G1. 下单后撮合超时，如何避免重复冻结？

**参考答：**  
reserve 幂等 + 订单状态可查询；Place 带业务键；超时进入补偿查询，禁止盲重试第二笔冻结。目标态用命令表/Outbox。

### G2. at-least-once 下如何做到「业务 exactly-once」？

**参考答：**  
无法依赖中间件全局 exactly-once；用幂等键 + 去重表/inbox + 对账。面试忌说「上了 Kafka 就 exactly-once」。

### G3. 分区双活撮合为什么危险？

**参考答：**  
同一 symbol 两写者 → 簿分叉、成交不可重放、资金对不上。需单写者 + fencing token / 选主。

---

## H. 安全 · 托管 · 合规意识

### H1. API Key HMAC 相对 JWT Session 的价值？

**参考答：**  
程序化交易无浏览器会话；签名防篡改与重放（timestamp/recvWindow）；权限细分（只读/交易/提现）。本仓未实现，属 P1。

### H2. 为什么提现/主网签名要独立安全域？

**参考答：**  
热冷钱包、HSM/MPC、多级审批、地址白名单，与普通 CRUD 权限模型不同。CMTA 等公开标准谈密钥生命周期。默认禁用。

### H3. 管理端改余额的正确姿势？

**参考答：**  
禁止直接 UPDATE balance；走受控会计分录 + 审批 + 审计日志；双人原则。

---

## I. 性能 · 容量 · 工程管理

### I1. 如何科学谈 TPS/延迟？

**参考答：**  
先定场景（单一 symbol、LIMIT、深度）、方法论（ARCH-019）、可复现压测、瓶颈分层（撮合 CPU、DB 清算、WS）。无数据不宣称「对标币安性能」。

### I2. 研发负责人如何排生产债务 vs 新功能？

**参考答：**  
红灯债务（重复结算、不可恢复、无法对账）优先于功能蔓延。本仓规则：status 红时优先 journal/对账/Outbox/安全。

### I3. 怎样才算里程碑完成？

**参考答：**  
业务验收文档 + **真实执行**的自动化测试记录 + PROJECT-STATUS 更新债务 + 未过 ARCH-020 不贴 production-ready 标签。

---

## J. 结合本仓库的「现场题」（打开 IDE）

### J1. 从 `OrderService.place` 讲到钱被冻住的那一行。

**期望：** 指出 filters → `ledgerService.reserve` → 再 `matchingClient.place`；强调顺序。

### J2. `ClearingService.applyTrade` 如何防重复结算？

**期望：** 先查 `trades.trade_id`；settle 幂等键；事务边界。

### J3. 若把 `Money.normalize` HALF_UP 放回过滤器前会怎样？

**期望：** 非法 tick 被抹平通过，违反公开过滤器语义与 M8 设计；资金与撮合可能积微误差。

### J4. 前端 WS 断线策略？

**期望：** 重连订阅 + REST 轮询兜底（本仓 invalidate Query）；私有用户流尚未做。

### J5. 给你一周，下一刀切什么？为什么？

**期望示例：** API Key HMAC（安全 P1）或 IOC/FOK（协议完整）；说明不写真实提现；给出验收标准与测试。

---

## K. 反模式清单（答错即扣分）

| 反模式 | 为何不合格 |
|--------|------------|
| float/double 金额 | 精度与对账灾难 |
| 撮合直接 UPDATE 余额 | 权威分裂 |
| 静默吞掉清算异常 | 资金悬空 |
| 以 Redis 余额为准 | 丢数据即丢钱 |
| 「Kafka 保证不丢且刚好一次」 | 概念错误 |
| 无证据宣称百万 TPS | 诚信与 ARCH-019 |
| 未审计改历史分录 | 不可追溯 |
| Demo 通过即上真实资金 | 违规与安全事故 |

---

## L. 速记卡片（1 分钟版）

```text
权威: Ledger=钱 / Matching=簿 / OMS=订单投影
顺序: 过滤 → 冻结 → 撮合 → 清算 → Outbox行情
幂等: clientOrderId / reserve / settle:tradeId / inbox
恢复: snapshot + journal + engineEpoch
禁止: float、撮合改余额、Redis当账本、双活写同symbol
对标: 币安公开API行为；不对标未公开内部与性能
现状: M0–M8 功能切片；未过 ARCH-020
```

---

## M. 推荐自测路径（2 小时）

1. 默画 §B1 架构与权威表（15min）  
2. 口述一笔 LIMIT 买卖成交的账本分录（20min）  
3. 打开 `OrderService` / `ClearingService` / `OrderBook` 讲调用链（30min）  
4. 抽答本题库 C/D/E/F 各 2 题（40min）  
5. 用反模式清单自检表述（15min）  

延伸：Blueprint 五问 + ARCH-009/011/012/013/015。  
