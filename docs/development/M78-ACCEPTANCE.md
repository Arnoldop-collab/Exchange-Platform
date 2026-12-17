# M78 验收记录 — Spot Funding 钱包划转

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `POST/GET /sapi/v1/asset/transfer`（`MAIN_FUNDING`/`FUNDING_MAIN`）、`POST /sapi/v1/asset/get-funding-asset` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 账户 | LOCAL `FUNDING` 账户（注册创建 / 划转懒创建） |
| 划转 | 复式：Dr from USER_AVAILABLE / Cr to USER_AVAILABLE |
| 幂等 | 可选 `idempotencyKey` → `xfer:{userId}:{key}` |
| 历史 | 默认近 7 天；窗口 ≤ 6 个月；`type` 必填 |
| 拒绝 | `MAIN_UMFUTURE` 等合约/杠杆类型 |

## 已交付

- Flyway `V35__funding_wallet_transfers.sql`
- `LedgerService.walletTransfer`
- `AssetTransferService` + controller
- 注册时创建 FUNDING 账户

## 已验证

| 用例 | 结果 |
|------|------|
| `AssetTransferServiceTest` | PASS |
| `MAIN_UMFUTURE` 拒绝 `TRANSFER_TYPE_UNSUPPORTED` | PASS |
| `POST /asset/transfer` MAIN_FUNDING 幂等 `reused=true`；FUNDING_MAIN | PASS |
| `GET /asset/transfer` 历史；`get-funding-asset` USDT=5 | PASS |

## 范围外

- 合约/杠杆万能划转  
- Funding 链上出入金  
- **不**标记 production-ready  
