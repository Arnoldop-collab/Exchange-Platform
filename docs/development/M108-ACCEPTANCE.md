# M108 验收记录 — Spot 提现历史 addressTag / completeTime

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `GET /sapi/v1/capital/withdraw/history`；apply `addressTag`；`completeTime`；`status` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| addressTag | 投影 `capital_withdraw_applies.address_tag`（无 apply 行为空串） |
| status 过滤 | 仅 `0/1/2/3/4/6/7`；否则 `INVALID_STATUS` |
| completeTime | 进行中 `0/2/4/7` → `""`；终态 `1/3/6` → UTC `yyyy-MM-dd HH:mm:ss` |

## 已交付

- `CapitalHistoryService` SELECT `address_tag` + 投影
- `assertWithdrawStatus` / `withdrawCompleteTime`

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalHistoryServiceTest` | PASS |
| 冒烟：pending apply 有 tag 且 completeTime 空；complete 后有值；坏 status 拒 | PASS（`M108_SMOKE_PASS=True`） |

## 范围外

- 主网签名 / Travel Rule 提现问卷  
- **不**标记 production-ready  
