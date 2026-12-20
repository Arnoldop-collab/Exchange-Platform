# M130 验收记录 — Spot 子账户 SPOT 万能划转

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance `POST /sapi/v1/sub-account/universalTransfer`；`GET .../sub/transfer/history` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| universalTransfer | LOCAL 仅 `SPOT↔SPOT`；from/to 空=主账户邮箱 |
| 场景 | master→sub / sub→master / sub→sub |
| clientTranId | 可选；幂等回放 |
| 账本 | `LedgerService.walletTransfer` 复式 |
| transfer/history | from/to 不可同时传；默认 from=master；窗 ≤30 天 |

## 已交付

- Flyway `V65__sub_account_transfers.sql`
- `SubAccountService.universalTransfer` / `transferHistory`
- Controller + RateLimit + 单测

## 已验证

| 用例 | 结果 |
|------|------|
| `SubAccountServiceTest` + `RateLimitServiceTest` | PASS |
| 冒烟：master→sub 划转 + 幂等 + history | PASS（`M130_SMOKE_PASS=True`） |

## 范围外

- USDT_FUTURE / MARGIN 等账户类型  
- 合约模拟（继续延后至 M132+）  
- **不**标记 production-ready  
