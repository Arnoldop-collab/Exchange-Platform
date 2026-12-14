# ADR-009 外部交易所 Adapter
- **Status**: Accepted
## Context
需要验证公开 API 协议，但不能与本地撮合混淆。
## Decision
`integrations/binance-adapter` 实现 Exchange Adapter 接口；独立配置与数据命名空间；默认不启用真实资金。
## Alternatives
核心硬编码 Binance SDK。
## Consequences
可替换其他交易所；多一层转换。
## Risks
误把 Testnet 余额当本地资产 → 强制 source 字段。
