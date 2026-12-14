# ADR-010 模拟交易与真实交易隔离
- **Status**: Accepted
## Context
研究平台可能同时接 Testnet 与本地模拟。
## Decision
LOCAL / TESTNET / MARKET_DATA 三模式；独立账户空间、订单存储、资产模型；主网提现默认关闭。
## Alternatives
单一模式；共享余额表加 flag（否决）。
## Consequences
表与 API 需带 mode/source；前端切换明确。
## Risks
UI 混淆 → 显著模式标识。
