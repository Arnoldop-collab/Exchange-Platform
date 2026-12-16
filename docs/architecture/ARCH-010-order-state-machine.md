# ARCH-010 订单状态机

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-010 |
| 版本 | 1.1.0 |
| 状态 | Draft · 待评审 |
| 更新日期 | 2026-12-17 |
| 对标 | Binance Spot 订单状态语义（公开文档） |

---

## 1. 状态集合

| 状态 | 含义 | 终端 |
|------|------|------|
| NEW | 已受理并冻结，可能在簿或待撮合 | 否 |
| PARTIALLY_FILLED | 部分成交 | 否 |
| FILLED | 完全成交 | 是 |
| CANCELED | 用户/系统撤销剩余 | 是 |
| REJECTED | 受理失败（未冻结或已回滚） | 是 |
| EXPIRED | TIF 到期（IOC/FOK/GTD） | 是 |

> 实现可保留内部 ACCEPTED；对外 JSON 对齐 Binance 常用状态名。

## 2. 合法迁移

```text
NEW → PARTIALLY_FILLED | FILLED | CANCELED | EXPIRED | REJECTED*
PARTIALLY_FILLED → PARTIALLY_FILLED | FILLED | CANCELED | EXPIRED
FILLED → ∅
CANCELED → ∅
REJECTED → ∅
EXPIRED → ∅
```

\*REJECTED 主要用于未成功落单；已 NEW 后原则上不回 REJECTED，而用 CANCELED/EXPIRED。

## 3. 事务边界

| 迁移 | 必须同事务完成 |
|------|----------------|
| → NEW | 幂等检查 + reserve + insert order |
| FILL | settle（若本边需要）+ executedQty/cumQuote + status + trade 行 |
| → CANCELED | matching cancel 确认 + release 剩余冻结 + status |

## 4. 不变量

- 禁止终端状态再迁移  
- `executedQty` 单调不减且 ≤ `origQty`  
- 已成交数量不可被撤单“收回”  
- 每个迁移写 `order_events`  

## 5. 现状与差距

- 已有：NEW / PARTIALLY_FILLED / FILLED / CANCELED / EXPIRED（IOC/FOK/GTX/STP/GTD）  
- GTD：`goodTillDate` + OMS 扫单到期（M63）  
- 缺口：乱序 event 防护（sequence）、撮合内嵌 GTD 时钟  

## 6. GTD 到期路径

```text
LIMIT + timeInForce=GTD + goodTillDate
  → 入簿 NEW
  → GtdExpiryScheduler（due）
  → matching cancel + release + EXPIRED
```

