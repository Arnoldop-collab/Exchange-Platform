# ARCH-002 领域边界

| 文档编号 | ARCH-002 |
| 版本 | 0.1.0 |

## 1. 设计背景

`exchange-core` 为模块化单体，必须清晰领域边界，禁止跨模块直接访问 Repository。

## 2. 业务目标

保证账户、交易、资金、行情、风控可独立演进，并为未来拆服务预留接口。

## 3. 架构原则

- 模块间仅通过 Application Service API 与领域事件协作。
- 禁止循环依赖；`common` 不含业务规则。
- 撮合协议（命令/事件）单独版本化，供 core 与 matching-engine 共用（后续可抽 `exchange-protocol` 模块）。

## 4. 模块职责矩阵

| 模块 | 拥有的数据 | 对外能力 | 禁止 |
|------|------------|----------|------|
| identity | users, roles, sessions | 认证鉴权 | 改余额 |
| account | 账户实体 | 开户查询 | 直接记账 |
| order | orders, order_events | 下单撤单查询 | 改订单簿 |
| trading | 交易编排门面 | 用例 API | 持有资金真相 |
| asset | assets, symbols, balance 投影读模型协调 | 配置与展示 | 绕过 ledger 改余额 |
| ledger | 分录、事务 | reserve/settle/release | 被 UI 直接写 |
| clearing | settlement | 消费成交记账 | 撮合 |
| wallet | deposit/withdraw | 模拟充提 | 私钥签名默认路径 |
| market | ticker/kline 读模型 | 行情 API/WS | 阻塞撮合线程 |
| risk | rules/hits | preTrade | 静默改账 |
| futures | 合约账户（后期） | 模拟合约 | 与现货混账 |
| admin | 无独立资金表 | 管理用例 | 无审计写资金 |
| common | 技术组件 | 工具 | 业务决策 |

## 5. 依赖方向

```mermaid
flowchart TD
  admin --> order
  admin --> ledger
  trading --> order
  trading --> risk
  trading --> ledger
  order --> risk
  clearing --> ledger
  wallet --> ledger
  market --> order
  futures --> ledger
  futures --> risk
```

## 6. 与独立进程边界

- **matching-engine**：只接受 OrderCommand，输出 Book/Trade/OrderEvent；不直连用户余额表做扣款。
- **binance-adapter**：独立集成边界；DTO 转换；独立配置前缀 `binance.*`。

## 7. 验收标准

- [ ] 包结构与模块表一致
- [ ] Cursor 规则禁止跨模块 Repository 访问
- [ ] 架构评审确认依赖方向
