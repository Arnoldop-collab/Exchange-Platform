# M114 验收记录 — Spot networkList 合约地址投影

| 属性 | 值 |
|------|-----|
| 日期 | 2026-12-19 |
| 对标 | Binance `GET /sapi/v1/capital/config/getall` → `networkList.contractAddress` / `contractAddressUrl` |
| 服务 | core `:18091` |

## 语义

| 项 | 行为 |
|----|------|
| 配置 | `capital_network_limits.contract_address` / `contract_address_url` |
| getall | networkList 投影上述字段；缺省空串（原生币） |
| 种子 | USDT → `LOCAL-USDT-CONTRACT` + `local://explorer/token/` |
| ops | `POST /ops/capital/network/contract` 更新（null 保留；空串清空） |

## 已交付

- Flyway `V58__capital_network_contract.sql`
- `CapitalConfigService.networkLimits` / `localNetwork` / `updateNetworkContract`
- CapitalController ops 端点

## 已验证

| 用例 | 结果 |
|------|------|
| `CapitalConfigServiceTest`（含 contract 投影/ops） | PASS |
| 冒烟：USDT 种子合同字段；BTC 空；ops 更新后 getall 可见 | PASS（`M114_SMOKE_PASS=True`） |

## 范围外

- 主网真实合约校验 / explorer 深链  
- **不**标记 production-ready  
