# PRD-003 现货交易（Spot Trading）

| 属性 | 值 |
|------|-----|
| 文档编号 | PRD-003 |
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

---

## 1. 业务目标

实现可验证的现货交易：用户对交易对提交买卖单，系统完成校验、风控、资金预冻结、撮合、清算与结果通知，形成完整资金与订单闭环。

---

## 2. 功能范围

| 能力 | 说明 |
|------|------|
| 订单类型 | LIMIT、MARKET |
| 有效期 | GTC、IOC、FOK |
| 方向 | BUY、SELL |
| 成交 | 全部成交、部分成交 |
| 撤单 | 单笔、按交易对批量 |
| 查询 | 当前委托、历史委托、成交明细 |
| 标识 | orderId、clientOrderId、tradeId、sequenceId、idempotencyKey |

---

## 3. 交易规则（交易对维度）

每个交易对配置：

- `base_asset` / `quote_asset`
- `price_tick` / `qty_step`
- `min_qty` / `max_qty` / `min_notional`
- `status`: TRADING / HALT / BREAK
- `maker_fee_bps` / `taker_fee_bps`

下单校验顺序：参数格式 → 交易对状态 → 精度与最小名义 → 账户状态 → 盘前风控 → 余额冻结。

---

## 4. 业务流程图

```mermaid
flowchart TD
  A[提交订单] --> B[参数与精度校验]
  B -->|失败| R1[REJECTED]
  B --> C[盘前风控]
  C -->|拒绝| R1
  C --> D[余额预冻结]
  D -->|不足| R1
  D --> E[订单 NEW 持久化]
  E --> F[发送撮合事件]
  F --> G{撮合结果}
  G -->|成交| H[清算记账]
  G -->|挂单| I[留在订单簿]
  G -->|IOC未成交部分| J[取消剩余并解冻]
  G -->|FOK无法全成| K[整单取消并解冻]
  H --> L[更新订单状态]
  I --> L
  J --> L
  K --> L
```

---

## 5. 系统交互图

```mermaid
sequenceDiagram
  participant U as User
  participant OMS as Order
  participant Risk as Risk
  participant Led as Ledger
  participant ME as Matcher
  participant Clr as Clearing

  U->>OMS: placeOrder(clientOrderId)
  OMS->>OMS: 幂等检查
  OMS->>Risk: preTradeCheck
  OMS->>Led: reserve(buy:quote / sell:base)
  OMS->>ME: OrderAccepted
  alt 限价可撮合
    ME->>Clr: TradeGenerated
    Clr->>Led: settle(trade + fee)
  else 挂单
    ME-->>OMS: Resting
  end
  OMS-->>U: order snapshot
```

---

## 6. 订单状态机

```mermaid
stateDiagram-v2
  [*] --> NEW
  NEW --> PARTIALLY_FILLED: 部分成交
  NEW --> FILLED: 完全成交
  NEW --> CANCELED: 撤单/IOC剩余
  NEW --> REJECTED: 校验/风控失败
  NEW --> EXPIRED: 有效期到期(预留)
  PARTIALLY_FILLED --> FILLED: 剩余成交
  PARTIALLY_FILLED --> CANCELED: 撤销剩余
  PARTIALLY_FILLED --> EXPIRED: 到期
```

**合法转换**：仅允许上图边；禁止直接改历史终态。

---

## 7. 撮合语义（产品层）

- 价格优先、同价时间优先（FIFO）。
- BUY 可成交条件：买价 ≥ 最优卖价；SELL：卖价 ≤ 最优买价。
- MARKET：吃单至数量/名义满足或流动性耗尽；保护价可选（后期）。
- 成交价：通常取被动方（挂单）价格。
- 部分成交后剩余继续挂单（GTC）或按 TIF 处理。

详见 [ARCH-003](../architecture/ARCH-003-matching-engine.md)。

---

## 8. 异常场景

| 场景 | 预期 |
|------|------|
| 重复 clientOrderId | 返回首次订单 |
| 撤单与成交并发 | 已成交部分不可撤销；剩余可撤；冻结按剩余释放 |
| 市价无流动性 | 能成多少成多少（可配置为拒单） |
| 交易对 HALT | 拒新单；可撤单 |
| 撮合未确认成功 | 不对用户宣称 FILLED；不对账本结算 |

---

## 9. 验收标准

- [ ] LIMIT 买卖可撮合并产生 trade
- [ ] 部分成交后余额与挂单数量一致
- [ ] 撤单释放未成交冻结
- [ ] IOC/FOK 行为符合定义
- [ ] 订单状态机测试覆盖所有合法/非法转换
- [ ] 禁止用静态假数据返回“成交成功”

---

## 10. 开放假设

1. 第一阶段仅现货；杠杆现货不做。
2. MARKET 默认允许部分成交至流动性耗尽。
3. 自成交（同一用户买卖对敲）第一阶段允许，后续可加 STP。
4. 手续费从成交额 quote 或按方向扣减（假设：买方多付 quote 手续费，卖方从 quote 收入扣费）。

---

## 11. 技术风险

- 冻结与撮合之间的窗口竞态 → 单账户余额更新串行化 + 幂等 reservation。  
- 过早推送不可恢复成交 → 先本地持久化再下游发布。
