# M81 验收记录 — Convert exchangeInfo / assetInfo / tradeFlow

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-18 |
| 对标 | Binance Spot `GET /sapi/v1/convert/exchangeInfo`、`assetInfo`、`tradeFlow` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| exchangeInfo | 可兑换币对 + LOCAL 上下限；可按 from/to 过滤 |
| assetInfo | 可兑换资产 `fraction` = precision_scale |
| tradeFlow | 必填 start/end；窗口 ≤ 30 天；`moreData` 分页提示 |
| getQuote | 校验金额落在 LOCAL 上下限内 |

## 已交付

- `ConvertService.exchangeInfo` / `assetInfo` / `tradeFlow`
- Controller + 限频；报价限额校验

## 已验证

| 用例 | 结果 |
|------|------|
| `ConvertServiceTest` | PASS |
| `GET /convert/exchangeInfo` 公开；USDT→BNB 限额 | PASS |
| `GET /convert/assetInfo`；`tradeFlow` 含 M80 成交；>30 天拒绝；限额校验 | PASS |

## 范围外

- FUNDING/EARN Convert  
- 实时做市  
- 合约模拟  
- **不**标记 production-ready  
