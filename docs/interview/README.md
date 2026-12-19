# 交易所架构 / 研发负责人 · 面试与知识库

本目录基于 **本仓库 Exchange-Platform** 的真实设计与实现，对标 **Binance Spot 公开文档行为** 与行业工程实践整理，供架构师、研发负责人面试与内训使用。

| 文档 | 用途 |
|------|------|
| [01-EXCHANGE-CORE-ARCHITECTURE.md](01-EXCHANGE-CORE-ARCHITECTURE.md) | 核心架构图、服务、技术栈、业务/技术链路、核心表、代码地图 |
| [02-INTERVIEW-QA-BANK.md](02-INTERVIEW-QA-BANK.md) | 面试题库（含参考答与追问） |
| [03-SPOT-WALLET-AND-MARKET-OPS.md](03-SPOT-WALLET-AND-MARKET-OPS.md) | Spot 钱包/开盘下架：表、接口、链路、原理（M73–M101） |

## 强制边界

- **可对标**：公开 REST/WS、过滤器、订单语义、行业复式账本/幂等/Outbox。
- **不可声称**：币安内部未公开架构、容量、风控细节；或本仓库已达生产资金托管资格。
- 权威蓝图：[PRODUCTION-ARCHITECTURE-BLUEPRINT](../architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md)
- 实现进度：[PROJECT-STATUS](../../PROJECT-STATUS.md)

## 建议阅读顺序

1. Blueprint 五问 → ARCH-009 交易协议 / 金融不变量  
2. 本目录 01 架构手册（对照代码）  
3. 本目录 02 题库自测（先口述再对答案）  
