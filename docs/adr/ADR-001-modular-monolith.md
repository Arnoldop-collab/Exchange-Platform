# ADR-001 模块化单体与微服务边界

- **Status**: Accepted
- **Date**: 2026-12-14

## Context

需要完整交易所能力，但团队与阶段不适合一开始拆几十个微服务。

## Decision

业务域放在 `exchange-core` 模块化单体；`matching-engine` 与 `binance-adapter` 独立进程/模块。按性能与边界成熟度再拆服务。

## Alternatives

1. 一开始全微服务  
2. 全部含撮合的单进程

## Consequences

+ 交付快、事务简单、边界清晰可演进  
− 单体变大需严格包纪律

## Risks

模块边界腐化 → Cursor 规则 + Code Review 约束
