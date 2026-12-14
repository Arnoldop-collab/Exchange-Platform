# ADR-002 Java 技术栈

- **Status**: Accepted

## Context

需要成熟生态、强类型与金融级库支持。

## Decision

Java 21 + Spring Boot 3.3.x + MyBatis-Plus + MapStruct + Spring Security + SpringDoc + JUnit5 + Testcontainers；Maven 多模块。

## Alternatives

Kotlin；Quarkus；JPA-only。

## Consequences

与既有 Java 背景匹配；需控制反射/启动内存。

## Risks

版本漂移 → 父 POM 统一管理。
