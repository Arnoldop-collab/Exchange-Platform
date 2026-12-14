# 本地项目初始化方案（已执行基线）

| 配置项 | 确定方案 |
|--------|----------|
| 本地路径 | `D:\Exchange-Platform` |
| 前端 | **全新** React + TypeScript（exchange-web / exchange-admin） |
| 后端 | **全新** Java 21 + Spring Boot（gateway + modular core） |
| 撮合 | 独立 Java 进程 matching-core |
| 数据库 | PostgreSQL 16 |
| 缓存 | Redis 7 |
| 消息 | Kafka |
| 部署 | Docker Compose |
| 交易模式 | LOCAL + TESTNET Adapter + MARKET_DATA |
| 第一阶段 | M0：工程初始化、架构文档、基础设施（**不开发完整交易业务**） |

## 架构选型摘要

前后端分离 + 模块化业务核心 + 独立撮合 + 事件驱动。  
详见 ADR-001～010 与 ARCH-001。

## 验收

见 `docs/development/M0-ACCEPTANCE.md`（执行验证后更新）。
