# 编码规范

## 通用

- 先读现有代码与文档再改。
- 一次只做一个明确业务任务。
- 禁止用 TODO 冒充完成；禁止 Mock 冒充真实成交。

## Java

- 资金：`BigDecimal`，明确 `MathContext`/scale。
- 模块间不直接注入他模块 Mapper/Repository。
- 公共 API 变更做兼容分析。
- 日志含 `traceId`；禁止打印密钥。

## Frontend

- 用户可见文案走 i18n。
- 不要硬编码品牌仿冒资产。
- 服务器状态用 TanStack Query；本地 UI 状态用 Zustand。

## SQL

- 所有变更提供迁移脚本；禁止手改生产数据充当迁移。
