# ADR-008 Docker 本地开发架构
- **Status**: Accepted
## Context
需可重复本地环境。
## Decision
Docker Compose 管理中间件与监控；应用默认宿主机运行便于调试；提供一键脚本。
## Alternatives
全容器含 App；仅本地安装中间件。
## Consequences
开发体验好；需统一端口与 .env。
## Risks
Desktop 未启动 → 文档提示。
