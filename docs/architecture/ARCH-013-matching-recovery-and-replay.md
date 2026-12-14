# ARCH-013 撮合恢复与重放

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-013 |
| 版本 | 1.0.0 |
| 状态 | Draft · 待评审 |

---

## 1. 确定性要求

相同初始快照 + 相同命令序列 → 相同成交与簿状态（字节级可黄金文件比对关键字段）。

## 2. 目标运行模型

- 每 symbol 单写者线程/Actor  
- 命令：`Place` / `Cancel`（含 orderId）  
- 每条成功命令分配单调 `sequenceId`  
- 先写 **journal**，再改内存簿，再对外发布  

## 3. Snapshot + Journal

| 组件 | 内容 |
|------|------|
| Snapshot | 每 N 序列或定时：全量簿 + lastSequence |
| Journal | 追加命令与结果摘要 |
| 恢复 | 载入最近 snapshot → 重放之后 journal |

## 4. 故障场景

| 场景 | 期望 |
|------|------|
| 进程被杀 | 重启后重放，簿与序列恢复 |
| 磁盘 journal 损坏 | 拒绝启动或只读告警；人工介入 |
| 重复 Place 同 orderId | 拒绝或返回原结果 |
| OMS 与引擎分歧 | 对账工具；以 journal 为准重建引擎，OMS 按 trade 幂等 |

## 5. 自成交保护（STP）

策略可配置：`NONE` / `EXPIRE_TAKER` / `EXPIRE_MAKER` / `EXPIRE_BOTH`（语义对标公开文档，实现后补测试）。

## 6. 现状（2026-12-15）

- 已实现：本地文件 journal + snapshot、启动重放、engineEpoch 作用域 tradeId、STP EXPIRE_TAKER  
- 仍缺：Kafka 发布、强制 fsync 策略配置化、撮合多活/failover、与 OMS 的自动簿对账  

## 7. 验收门槛

- [x] 崩溃恢复后 sequence 与簿一致（单测）  
- [x] 重放黄金测试纳入模块测试  
- [x] 重复 Place 同 orderId 不产生重复成交（幂等返回）  
- [ ] 生产级 fsync/多副本演练  
- [ ] Outbox 对接 OMS
