# ADR-003 React 前端架构

- **Status**: Accepted

## Context

需要交易终端与管理后台分离，统一规范。

## Decision

Vite + React + TypeScript；Ant Design + Tailwind；Zustand + TanStack Query；Lightweight Charts；i18n：en-US / zh-CN / zh-TW。两应用：`exchange-web`、`exchange-admin`。

## Alternatives

Next.js 全栈；单应用多路由角色。

## Consequences

部署简单、职责清晰；需共享设计 token（后期抽 package）。

## Risks

UI 过度复刻品牌资产 → 自有视觉与文案。
