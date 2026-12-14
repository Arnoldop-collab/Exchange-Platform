# M0 阶段验收报告

| 属性 | 值 |
|------|-----|
| 阶段 | M0 Architecture Foundation |
| 日期 | 2026-12-14 |
| 路径 | `D:\Exchange-Platform` |
| 结论 | **工程与基础设施已验证；等待人工文档审核** |

---

## 1. 本次完成任务

1. 环境检查 `ENVIRONMENT-CHECK.md`
2. 产品 / 架构 / ADR / DB / API / 安全 / 部署文档
3. Cursor 规则 `.cursor/rules/*.mdc`（00–08）
4. 后端 Gateway + Core、撮合 matching-core、binance-adapter 骨架
5. 前端 exchange-web / exchange-admin（i18n + Ant Design 骨架）
6. Docker Compose + 启停/健康脚本
7. 编译、前端构建、中间件健康、应用 `/actuator/health` 验证

## 2. 创建 / 主要文件（摘要）

- `docs/**` 全套 M0 文档
- `backend/**`、`matching-engine/**`、`integrations/binance-adapter/**`
- `frontend/exchange-web/**`、`frontend/exchange-admin/**`
- `deployment/docker-compose/docker-compose.yml`
- `scripts/infra-*.ps1`
- `.cursor/rules/*.mdc`、`README.md`、`PROJECT-STATUS.md`、`.env.example`

## 3. 已执行命令与测试结果

| 检查项 | 结果 |
|--------|------|
| `mvn -f backend/pom.xml -DskipTests package` | **PASS** |
| `mvn -f matching-engine/pom.xml -DskipTests package` | **PASS** |
| `mvn -f integrations/binance-adapter/pom.xml -DskipTests package` | **PASS** |
| `exchange-web` / `exchange-admin` `npm run build` | **PASS** |
| PostgreSQL healthy (`:5432`) | **PASS** |
| Redis healthy (`:16379→6379`) | **PASS** |
| Kafka healthy (`:9092`) | **PASS** |
| ClickHouse healthy (`:8123`) | **PASS** |
| Prometheus healthy + HTTP | **PASS** |
| Grafana healthy + `/api/health` | **PASS** |
| gateway `:18090` health + meta | **PASS** |
| core `:18091` health + meta | **PASS** |
| matching `:18092` health | **PASS** |
| binance-adapter `:18093` health | **PASS** |

### 端口冲突处理（本机）

本机已有 `sl-pt-redis:6379`、`deploy-nginx:8080`、`sl-pt-rmq-console:8082` 等占用，因此本地映射调整为：

- Redis 宿主端口 **16379**
- 应用端口 **18090–18093**

## 4. 技术决策

- 模块化单体 + 独立撮合（ADR-001/004）
- LOCAL / TESTNET / MARKET_DATA 三模式隔离（ADR-010）
- 账本权威；Redis/Kafka 非资金真相源（ADR-005/006）

## 5. 人工验收清单（18 项）

| # | 项 | 状态 |
|---|----|------|
| 1 | 项目目录结构完整 | PASS |
| 2 | exchange-web 创建成功 | PASS |
| 3 | exchange-admin 创建成功 | PASS |
| 4 | exchange-gateway 编译成功 | PASS |
| 5 | exchange-core 编译成功 | PASS |
| 6 | matching-core 独立编译成功 | PASS |
| 7 | binance-adapter 工程创建成功 | PASS |
| 8 | PostgreSQL 容器健康 | PASS |
| 9 | Redis 容器健康 | PASS |
| 10 | Kafka 容器健康 | PASS |
| 11 | ClickHouse 容器健康 | PASS |
| 12 | Prometheus / Grafana 可访问 | PASS |
| 13 | 系统架构图和业务文档完成 | 已生成 · **待你审阅** |
| 14 | 10 份 ADR 已建立 | PASS |
| 15 | Cursor 项目规则已建立 | PASS |
| 16 | README 本地启动说明完整 | PASS |
| 17 | 没有提交真实 API Key 或私钥 | PASS |
| 18 | Git 初始化提交 | git init 已完成 · **commit 待你确认** |

## 6. 遗留问题

1. 前端未完整接入 Tailwind（M0 以 Ant Design + i18n 骨架为主）
2. 未实现任何真实撮合/账本业务（按纪律）
3. Spring Boot 进程当前为验证用后台启动；日常开发请按 README 分终端启动
4. Git 首次 commit 未自动执行（需你确认后执行）

## 7. 下一步（审核通过后）

优先联合设计：**复式账本 + 订单状态机 + 撮合命令/事件协议**，再进入 M1 用户/账户/RBAC。

**M0 到此停止，等待人工审核。**
