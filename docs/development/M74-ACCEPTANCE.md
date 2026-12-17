# M74 验收记录 — Spot capital config / deposit address / accountSnapshot

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-17 |
| 对标 | Binance Spot `GET /sapi/v1/capital/config/getall`、`GET /sapi/v1/capital/deposit/address`、`GET /sapi/v1/accountSnapshot` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| config/getall | 资产列表 + 余额；`networkList` 仅 `LOCAL`；主网提现关闭 |
| deposit/address | 必填 coin；默认 network=LOCAL；地址幂等落库 |
| accountSnapshot | 仅 `type=SPOT`；返回当前余额单条 snapshotVos |
| 范围 | 无链上托管；`totalAssetOfBtc` LOCAL 暂为 `0` |

## 已交付

- Flyway `V32__capital_deposit_addresses.sql`
- `CapitalConfigService` / `AccountSnapshotService`
- `CapitalController` 三个查询端点

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest` / `AccountSnapshotServiceTest` | PASS |
| 冒烟：getall 含 LOCAL+余额；address 幂等；拒非 LOCAL；snapshot SPOT | PASS（`M74_SMOKE_PASS=True`） |

## 范围外

- 多链 network / 合约地址  
- 日终历史 snapshot 落库  
- **不**标记 production-ready  
