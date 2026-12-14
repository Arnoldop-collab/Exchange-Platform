# ADR-005 资金账本与资产模型
- **Status**: Accepted
## Context
资金错误不可接受。
## Decision
复式账本权威；余额投影；BigDecimal；冻结/结算幂等；Redis 非权威。
## Alternatives
只改余额表；用 Redis INCR 资金。
## Consequences
实现复杂；可对账可审计。
## Risks
分录设计不当 → 先固化分录表再编码。
