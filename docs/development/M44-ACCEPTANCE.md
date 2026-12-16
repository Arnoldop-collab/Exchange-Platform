# M44 验收记录 — GET /account/commission

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-16 |
| 对标 | Binance Spot `GET /api/v3/account/commission` |
| 服务 | core `:18091`（USER_DATA） |

## 语义

| 字段 | 行为 |
|------|------|
| `symbol` | 必填；未知交易对 → 400 |
| `standardCommission` | 来自 `symbols.maker_fee_bps` / `taker_fee_bps` → 小数费率 |
| `specialCommission` / `taxCommission` | LOCAL 固定 0 |
| `discount` | LOCAL 关闭（无 BNB 抵扣） |

## 已交付

- `AccountInfoService.commission` / `GET /api/v1/account/commission`
- 前端 `exchangeApi.accountCommission`
- 单测 `commissionBodyMapsStandardRates`

## 已验证

| 用例 | 结果 |
|------|------|
| `AccountInfoServiceTest` | PASS |
| 实机 /account/commission BTCUSDT | PASS（maker/taker=0.001） |
| 未知 symbol / 未认证 | PASS（400 / 403） |
| `npm run build` | PASS |
| 冒烟汇总 | PASS（`M44_SMOKE_PASS=True`） |

## 范围外

- VIP 等级差异化、BNB 折扣实扣、税务费率配置  
- **不**标记 production-ready  
