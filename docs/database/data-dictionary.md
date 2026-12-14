# 数据字典（初稿）

## 约定

- PK：主键；UK：唯一；FK：外键
- 金额：`NUMERIC(36,18)`（可按资产精度裁剪展示）
- 枚举存 VARCHAR，应用层强类型

## 核心表字段

### users
| 字段 | 类型 | 说明 |
|------|------|------|
| id | UUID | PK |
| email | VARCHAR(320) | UK |
| password_hash | VARCHAR(255) | Argon2id/BCrypt |
| status | VARCHAR(32) | ACTIVE/LOCKED/... |
| locale | VARCHAR(16) | zh-CN 等 |
| created_at | TIMESTAMPTZ | |

### orders
| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | PK |
| client_order_id | VARCHAR(64) | 用户侧幂等 |
| account_id | UUID | FK |
| symbol | VARCHAR(32) | |
| side | VARCHAR(8) | BUY/SELL |
| type | VARCHAR(16) | LIMIT/MARKET |
| tif | VARCHAR(8) | GTC/IOC/FOK |
| price | NUMERIC | 市价可空 |
| orig_qty | NUMERIC | |
| executed_qty | NUMERIC | |
| status | VARCHAR(32) | |
| mode | VARCHAR(16) | LOCAL/TESTNET |
| version | INT | 乐观锁 |

### ledger_entry
| 字段 | 类型 | 说明 |
|------|------|------|
| debit | NUMERIC | ≥0 |
| credit | NUMERIC | ≥0 |
| 约束 | | 同行 debit/credit 仅一侧 >0 |

更多表随迁移脚本迭代补全。
