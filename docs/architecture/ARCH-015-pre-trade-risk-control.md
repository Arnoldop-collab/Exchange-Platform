# ARCH-015 盘前风控

| 属性 | 值 |
|------|-----|
| 文档编号 | ARCH-015 |
| 版本 | 1.0.0 |
| 状态 | Draft · 待评审 |

---

## 1. 目标

在冻结资金与进入撮合前拦截不可接受订单，保护账本与市场质量。

## 2. 检查流水线（顺序固定）

1. 认证与账户状态  
2. 交易对状态（TRADING/HALT）  
3. 过滤器：价格精度、数量步进、MIN_NOTIONAL、最大名义（对标 exchangeInfo）  
4. 余额可冻额度  
5. 限频 / 自成交策略钩子  
6. 黑名单 / 合规冻结（后期）  

失败 → REJECTED，无冻结或冻结已回滚。

## 3. 与撮合边界

- 风控**不**改订单簿  
- 风控通过后才能 `reserve` + 发 Place  

## 4. 现状

已落地（LOCAL 切片）：

- `PreTradeFilters`：`PRICE_FILTER` / `LOT_SIZE` / `MIN_NOTIONAL` / `PERCENT_PRICE`，在 ledger reserve **之前**执行  
- `OpenOrderLimits`：`MAX_NUM_ORDERS` / `MAX_NUM_ALGO_ORDERS`（M27）  
- 非法 tick/step **拒绝**（禁止静默 HALF_UP 抹平）  
- `GET /api/v1/exchangeInfo` 返回币安风格 `filters[]`  
- 缺：独立 risk 微服务、黑名单、MAX_NUM_ICEBERG_ORDERS  

## 5. 验收

过滤器单测矩阵 + 拒绝路径无残留冻结 — 见 `docs/development/M8-ACCEPTANCE.md`、`M24-ACCEPTANCE.md`、`M27-ACCEPTANCE.md`。
