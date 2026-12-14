# ADR-007 数据库选型
- **Status**: Accepted
## Context
需要强事务与 JSON/DECIMAL 支持。
## Decision
PostgreSQL 16 主库；Redis 缓存；ClickHouse 分析；OpenSearch 后期审计检索。
## Alternatives
MySQL；Mongo 做账本（否决）。
## Consequences
运维熟悉度要求；本地 Compose 可运行。
## Risks
双写分析库延迟 → 异步投递。
