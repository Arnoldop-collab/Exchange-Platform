# M124 验收记录 — Convert tradeFlow 合并限价 SUCCESS

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-21 |
| 对标 | Binance Spot `GET /sapi/v1/convert/tradeFlow`（含限价成交） |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 市价单 | 继续读 `convert_orders` |
| 限价成交 | `convert_limit_orders` 且 `status=SUCCESS` 并入同一列表 |
| quoteId | 限价行合成 `LIMIT:` + orderId（无市价 quote） |
| 窗口 | startTime/endTime 必填；≤ 30 天；按 create_time_ms DESC |
| moreData | limit+1 探测（同 M81） |

## 已交付

- `ConvertService.tradeFlow` UNION ALL 市价 + 限价 SUCCESS
- `ConvertServiceTest.tradeFlowMergesLimitSuccessRows`

## 已验证

| 用例 | 结果 |
|------|------|
| `ConvertServiceTest` | PASS |
| 冒烟：limit place PROCESS → force fill SUCCESS → tradeFlow 含 `LIMIT:` | PASS（`M124_SMOKE_PASS=True`） |

## 范围外

- 实时 RFQ / 外部做市  
- 合约模拟（继续延后至 M125+）  
- **不**标记 production-ready  
