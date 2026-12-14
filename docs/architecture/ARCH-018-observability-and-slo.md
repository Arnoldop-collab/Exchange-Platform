# ARCH-018 可观测性与 SLO

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-018 |
| 版本 | 1.0.0 |
| 状态 | Draft · 待评审 |

---

## 1. 三大支柱

- Metrics：Prometheus  
- Logs：结构化 JSON + traceId  
- Traces：OpenTelemetry（目标）  

## 2. 关键 SLI（定义后方可写 SLO 数值）

| SLI | 说明 |
|-----|------|
| 下单成功率 | 非 5xx 且业务成功 |
| 下单延迟 | gateway→OMS 完成 P99 |
| 撮合→可见成交 | trade 对用户可查询延迟 |
| 账本过账失败率 | 应为 ~0；任何上升 P0 |
| 对账任务成功率 | 日/小时 |

**禁止**在无测量方法时宣称具体“百万 TPS”或随意 SLO。

## 3. 告警（最低）

- 账本不变量检查失败  
- 撮合心跳丢失  
- 对账差异  
- 错误率飙升  
- Outbox/Kafka 滞后  

## 4. 现状

Compose 含 Prometheus/Grafana；业务指标与 trace 未铺齐。
