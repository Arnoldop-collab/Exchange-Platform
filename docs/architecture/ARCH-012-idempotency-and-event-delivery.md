# ARCH-012 幂等与事件投递

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-012 |
| 版本 | 1.0.0 |
| 状态 | Draft · 待评审 |

---

## 1. 原则

**Kafka / HTTP 重试 ≠ 资金事务。**  
跨进程默认 **at-least-once**；正确性靠幂等键、状态机与对账，不靠“假设 exactly-once”。

## 2. 模式

### 2.1 同步（当前）

OMS 调 Matching HTTP → 返回 trades → Clearing 同库事务。  
匹配端短暂失败：订单已 NEW 且已冻结 → 需补偿/重试策略（待加强）。

### 2.2 目标：Transactional Outbox

1. 业务库事务内写业务行 + `outbox`  
2. Publisher 投递 Kafka  
3. 消费者按 `eventId`/`tradeId` 幂等处理  
4. Inbox 去重表  

## 3. 幂等资源表

| 资源 | 唯一键 |
|------|--------|
| 下单 | (accountId, clientOrderId) |
| 账本过账 | idempotency_key |
| 成交 | trade_id |
| 事件消费 | (consumer_name, event_id) |

## 4. 乱序与重复

- 订单更新携带 `sequenceId`；更旧序列丢弃  
- 重复 trade 结算直接 no-op  
- 禁止用“消费成功”代替“入账成功”

## 5. 验收

- 重复投递 1000 次同一 trade → 余额只变一次  
- Publisher 宕机恢复 → 无丢事件（Outbox 积压可排空）  
