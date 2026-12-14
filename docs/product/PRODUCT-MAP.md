# 产品业务地图（Product Map）

| 属性 | 值 |
|------|-----|
| 版本 | 0.1.0 |
| 状态 | Draft · 待审核 |

本文覆盖交易所完整产品域。未确认规则标记为 **OPEN QUESTION**，不得当作已定事实。

---

## 总览

```mermaid
flowchart TB
  subgraph Experience
    Web[exchange-web]
    Adm[exchange-admin]
  end
  subgraph Access
    GW[API Gateway]
    WSG[WS Gateway]
  end
  subgraph Core["exchange-core 模块化单体"]
    ID[Identity]
    AC[Account]
    ORD[Order/OMS]
    TR[Trading]
    AS[Asset]
    LD[Ledger]
    CL[Clearing]
    WA[Wallet]
    MK[Market]
    RK[Risk]
    FU[Futures]
    AD[Admin]
  end
  ME[Matching Engine]
  BA[Binance Adapter]
  Web --> GW
  Adm --> GW
  Web --> WSG
  GW --> Core
  ORD --> ME
  ME --> CL
  CL --> LD
  BA -.->|TESTNET 隔离| TR
```

---

## 模块卡片

### 1. User Center / Account
- **目标**：用户生命周期与账户实体
- **角色**：访客、用户、管理员
- **功能**：注册资料、账户状态、偏好
- **依赖**：Identity、Ledger（开户科目）
- **验收**：注册后具备可交易账户壳
- **OPEN**：是否强制邮箱验证

### 2. Identity & KYC
- **目标**：认证鉴权与身份标记
- **功能**：登录、JWT、RBAC、2FA、KYC 状态标记
- **状态机**：见 PRD-002
- **OPEN**：KYC 是否对接第三方（默认否）

### 3. Spot Trading
- **目标**：现货买卖闭环
- **输入**：订单参数；**输出**：订单/成交事件
- **依赖**：OMS、Risk、Ledger、ME
- **详见** PRD-003

### 4. Order Management (OMS)
- **目标**：订单编排与投影
- **详见** PRD-004

### 5. Matching Engine
- **目标**：确定性撮合
- **详见** ARCH-003；独立进程

### 6. Clearing & Settlement
- **目标**：成交 → 账本分录
- **不变量**：一成交一结算、可幂等

### 7. Asset Management
- **目标**：资产与交易对配置、余额投影展示
- **详见** PRD-005

### 8. Ledger
- **目标**：复式记账权威
- **详见** ARCH-004

### 9. Wallet / Deposit & Withdrawal
- **目标**：模拟充提；真实链上默认禁用
- **安全**：见 ARCH-006

### 10. Market Data
- **详见** PRD-006；三种模式来源隔离

### 11. Futures / Margin
- **详见** PRD-007；现货稳定后启动

### 12. Risk Management
- **详见** PRD-008

### 13. API Management
- **目标**：用户 API Key、权限范围、签名校验
- **优先级**：P2
- **OPEN**：是否兼容类 Binance 签名头布局（仅协议风格）

### 14. Admin / Audit / Monitoring
- **详见** PRD-009；监控见 ARCH-007

---

## 三种运行模式（关键）

| 模式 | 订单 | 资金 | 行情 |
|------|------|------|------|
| LOCAL | 本地 OMS+ME | 本地账本 | 本地成交衍生 |
| TESTNET | Adapter 下单 | 外部测试网账户（只读镜像可选） | Testnet 用户流 |
| MARKET_DATA | 无本地撮合下单 | 无本地资金变动 | 公开行情研究 |

**硬约束**：独立命名空间 / 存储 / `source` 标识，禁止混账。
