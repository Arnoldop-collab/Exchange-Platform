# ARCH-007 部署架构

| 文档编号 | ARCH-007 |
| 版本 | 0.1.0 |

## 1. 目标

M0 以 Docker Compose 提供本地一致环境；后续演进 Kubernetes。

## 2. 本地拓扑

```mermaid
flowchart TB
  subgraph compose[docker-compose]
    PG[postgres:5432]
    RD[redis:6379]
    KF[kafka:9092]
    CH[clickhouse:8123]
    PROM[prometheus:9090]
    GRAF[grafana:3000]
  end
  DEV[Host: gateway/core/matcher/web] --> compose
```

## 3. 端口规划（本地）

| 服务 | 端口 |
|------|------|
| exchange-web | 5173 |
| exchange-admin | 5174 |
| exchange-gateway | 18090 |
| exchange-core | 18091 |
| matching-core | 18092 |
| binance-adapter | 18093 |
| PostgreSQL | 5432 |
| Redis | 16379 |
| Kafka | 9092 |
| ClickHouse HTTP | 8123 |
| Prometheus | 9090 |
| Grafana | 3000 |

> 端口选择已避开本机其他 Docker 栈常见占用（如 6379/8080/8082）。

## 4. 配置原则

密码仅 `.env`（参考 `.env.example`）；镜像健康检查；命名卷持久化。

## 5. 验收

Compose 配置有效；核心中间件 healthy；README 可复现启动。
