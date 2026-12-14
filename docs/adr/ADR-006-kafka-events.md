# ADR-006 Kafka 事件驱动
- **Status**: Accepted
## Context
需解耦 OMS、撮合、清算、行情。
## Decision
Kafka 传 OrderCommand / TradeEvent / MarketEvent；消费端幂等；不把 Kafka 当事务账本。
## Alternatives
同步 RPC；DB Outbox only（可组合）。
## Consequences
最终一致；需幂等与顺序分区键（symbol）。
## Risks
重复消费 → idempotency keys。
