# 数据库 ERD（初稿）

| 版本 | 0.1.0 |
| 状态 | Draft |

## 1. 设计目标

覆盖用户、交易对、订单、成交、账本、冻结、充提、风控与审计的核心实体。金额 `NUMERIC`；时间 `TIMESTAMPTZ` UTC。

## 2. 逻辑 ER 图

```mermaid
erDiagram
  USERS ||--o{ USER_ROLES : has
  ROLES ||--o{ USER_ROLES : has
  USERS ||--o{ ACCOUNTS : owns
  ACCOUNTS ||--o{ ORDERS : places
  SYMBOLS ||--o{ ORDERS : listed
  ORDERS ||--o{ TRADES : fills
  ORDERS ||--o{ BALANCE_RESERVATIONS : freezes
  ACCOUNTS ||--o{ ACCOUNT_BALANCES : projects
  LEDGER_ACCOUNTS ||--o{ LEDGER_ENTRIES : posts
  LEDGER_TRANSACTIONS ||--o{ LEDGER_ENTRIES : contains
  USERS ||--o{ DEPOSIT_ORDERS : requests
  USERS ||--o{ WITHDRAW_ORDERS : requests
  USERS ||--o{ AUDIT_LOGS : acts

  USERS {
    uuid id PK
    varchar email UK
    varchar password_hash
    varchar status
  }
  ACCOUNTS {
    uuid id PK
    uuid user_id FK
    varchar type
    varchar mode
  }
  SYMBOLS {
    varchar symbol PK
    varchar base_asset
    varchar quote_asset
    int price_scale
    int qty_scale
    varchar status
  }
  ORDERS {
    bigint id PK
    varchar client_order_id
    uuid account_id
    varchar symbol
    varchar side
    varchar type
    varchar tif
    numeric price
    numeric orig_qty
    numeric executed_qty
    varchar status
    varchar mode
  }
  TRADES {
    bigint id PK
    bigint maker_order_id
    bigint taker_order_id
    varchar symbol
    numeric price
    numeric qty
  }
  LEDGER_TRANSACTIONS {
    bigint id PK
    varchar biz_type
    varchar biz_id
    varchar idempotency_key UK
  }
  LEDGER_ENTRIES {
    bigint id PK
    bigint tx_id FK
    varchar ledger_account_id
    numeric debit
    numeric credit
  }
  ACCOUNT_BALANCES {
    uuid account_id
    varchar asset
    numeric available
    numeric frozen
  }
```

## 3. 模式隔离

建议 schema 或字段 `mode`：`LOCAL` | `TESTNET`；Testnet 镜像表可加前缀 `ext_`。

## 4. OPEN QUESTIONS

1. OPEN：订单 ID 用雪花还是 DB sequence？
2. OPEN：账本是否独立 database/schema？
