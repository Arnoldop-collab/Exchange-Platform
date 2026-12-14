# ADR-004 撮合引擎独立进程
- **Status**: Accepted
## Context
撮合延迟与正确性要求高，不能被业务线程干扰。
## Decision
`matching-core` 独立 JVM 进程，经 Kafka 命令/事件通信；每 symbol 单写者。
## Alternatives
嵌入 Spring Bean；DB 轮询撮合。
## Consequences
运维多一进程；协议需版本化。
## Risks
发布与消费一致性 → Journal 先行。
