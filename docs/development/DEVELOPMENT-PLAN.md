# 开发计划（生产级）

## 定位

按 **Production-Grade Digital Asset Exchange** 建设：每个核心交易链路追求可验证的正确性、可靠性、安全性与可运维性。  
对标币安公开能力与行业最佳实践；**不**声称币安内部对等。

权威入口：[PRODUCTION-ARCHITECTURE-BLUEPRINT](../architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md) · [ARCH-020 生产准入](../architecture/ARCH-020-production-readiness.md) · [PROJECT-STATUS](../../PROJECT-STATUS.md)

## 里程碑

| 阶段 | 名称 | 功能交付 | 生产门禁（摘要） |
|------|------|----------|------------------|
| M0 | Architecture Foundation | 文档/骨架/Compose/规则 | 架构评审 |
| M1 | 身份账户权限 | 注册登录 JWT RBAC | 认证测试；后续 MFA |
| M2 | 复式账本 | 充值/冻结/结算不变量 | FI 测试；对账能力（债务） |
| M3 | OMS | LIMIT GTC 状态机 | 非法迁移测试 |
| M4 | 撮合引擎 | 价格时间优先成交 | **replay/journal（债务 P0）** |
| M5 | 清算与成交查询 | 双边结算、myTrades | 成交账务一致；对账作业（债务） |
| M4.1/M5.1 | 生产债务冲刺 | journal、对账、Outbox | 关闭 P0 债务项 |
| M6 | 行情与 WS | ticker/depth/trades/kline | 恢复+延迟证据 |
| M7 | 现货交易前端 | 模拟交易闭环 | E2E |
| M8 | 盘前过滤器 + exchangeInfo | PRICE/LOT/MIN_NOTIONAL | 拒绝无冻结 |
| M9 | API Key + HMAC | 程序化签名访问 | secret KMS 仍缺 |
| M10 | LIMIT IOC/FOK | 未成交不挂簿/全成或取消 | 单测+E2E |
| M11 | MARKET + K线 UI | 市价吃单 + lightweight-charts | 见 M11-ACCEPTANCE |
| M12 | quoteOrderQty + 多周期 K | MARKET BUY 按报价预算；1m/5m/15m/1h | 见 M12-ACCEPTANCE |
| M13 | 用户私有 WS | listenKey + executionReport/余额推送 | 见 M13-ACCEPTANCE |
| M14 | IP 白名单 + REST 限频 | API Key IP 限制；请求权重 429 | 见 M14-ACCEPTANCE |
| M15 | TOTP MFA | Authenticator 二次验证登录门禁 | 见 M15-ACCEPTANCE |
| M16 | 深度图 Depth | 累计深度 SVG + 订单簿量能条 + depth WS | 见 M16-ACCEPTANCE |
| M17 | 风控后台 / 审计 | admin 审计/用户/订单 + LOCAL bootstrap | 见 M17-ACCEPTANCE |
| M18 | 条件限价单 | STOP_LOSS_LIMIT / TAKE_PROFIT_LIMIT | 见 M18-ACCEPTANCE |
| M19 | OCO 订单组 | LIMIT + stop-limit 互斥撤销 | 见 M19-ACCEPTANCE |
| M20 | cancelReplace 改单 | 撤旧挂新（STOP_ON_FAILURE） | 见 M20-ACCEPTANCE |
| M21 | 撤销全部挂单 | DELETE openOrders | 见 M21-ACCEPTANCE |
| M22 | 增量 depthUpdate | Diff Depth Stream | 见 M22-ACCEPTANCE |
| M23 | GTX / LIMIT_MAKER | Post-only 拒吃单 | 见 M23-ACCEPTANCE |
| M24 | PERCENT_PRICE | 相对参考价百分比带 | 见 M24-ACCEPTANCE |
| M25 | MARKET SELL quoteOrderQty | 按收款目标市价卖 | 见 M25-ACCEPTANCE |
| M26 | STOP_LOSS / TAKE_PROFIT | 市价条件单 | 见 M26-ACCEPTANCE |
| M27 | MAX_NUM_ORDERS / ALGO | 挂单与条件单数量上限 | 见 M27-ACCEPTANCE |
| M28 | openOrders side 过滤 | GET/DELETE 按买卖方向 | 见 M28-ACCEPTANCE |
| M29 | bookTicker | 最优买卖价 REST/WS | 见 M29-ACCEPTANCE |
| M30 | K 线周期扩展 | 3m/30m/2h/4h/1d/1w | 见 M30-ACCEPTANCE |
| M31 | STP EXPIRE_MAKER/BOTH | 自成交防护扩展 | 见 M31-ACCEPTANCE |
| M32 | avgPrice / ticker/price | 均价与最新价 | 见 M32-ACCEPTANCE |
| M33 | ticker/24hr 全市场 | 可选 symbol / symbols 批量 | 见 M33-ACCEPTANCE |
| M34 | aggTrades / historicalTrades | 归集与历史成交 | 见 M34-ACCEPTANCE |
| M35 | openOrders type 过滤 | GET/DELETE 按 ord_type | 见 M35-ACCEPTANCE |
| M36 | ping/time + @aggTrade | 连通性与归集成交流 | 见 M36-ACCEPTANCE |
| M37 | allOrders / myTrades 过滤 | orderId/时间窗/fromId | 见 M37-ACCEPTANCE |
| M38 | PERCENT_PRICE avgPriceMins | VWAP 参考价百分比带 | 见 M38-ACCEPTANCE |
| M39 | 下单级 STP 模式 | selfTradePreventionMode | 见 M39-ACCEPTANCE |
| M40 | K线 1M + uiKlines | 月线分桶与别名 | 见 M40-ACCEPTANCE |
| M41 | GET /account | 账户快照与佣金权限 | 见 M41-ACCEPTANCE |
| M42 | MFA 备份码 | TOTP 一次性恢复码 | 见 M42-ACCEPTANCE |
| M43 | ticker/tradingDay | 时区交易日行情统计 | 见 M43-ACCEPTANCE |
| M44 | GET /account/commission | 按交易对佣金费率 | 见 M44-ACCEPTANCE |
| M45 | GET /ticker 滚动窗 | windowSize 行情统计 | 见 M45-ACCEPTANCE |
| M46 | POST /order/test | 下单校验不下单 | 见 M46-ACCEPTANCE |
| M47 | GET /order + bookTicker 批量 | 查询委托；全市场/多标最优价 | 见 M47-ACCEPTANCE |
| M48 | DELETE /order 查询撤单 | symbol + orderId/origClientOrderId | 见 M48-ACCEPTANCE |
| M49 | JWT refresh/logout | 轮换刷新令牌与注销吊销 | 见 M49-ACCEPTANCE |
| M50 | 模拟提现 | LOCAL 复式出金；主网仍关闭 | 见 M50-ACCEPTANCE |
| M51 | newOrderRespType | ACK/RESULT/FULL 下单响应 | 见 M51-ACCEPTANCE |
| M52 | GET /rateLimit/order | 未成交下单计数 + 响应头 | 见 M52-ACCEPTANCE |
| M53 | POST /orderList/oto | OTO：working 成交后激活 pending | 见 M53-ACCEPTANCE |
| M54 | POST /orderList/otoco | OTOCO：working + 挂起 OCO 对 | 见 M54-ACCEPTANCE |
| M55 | openOrderList / allOrderList | 订单列表查询与查询撤单 | 见 M55-ACCEPTANCE |
| M56 | exchangeInfo 能力标志 | oco/oto/otocoAllowed 与 STP 声明 | 见 M56-ACCEPTANCE |
| M57 | orderList/oco above/below | 新版 OCO 参数兼容 | 见 M57-ACCEPTANCE |
| M58 | Spot trailingDelta | 条件单回调跟踪 | 见 M58-ACCEPTANCE |
| M59 | Spot OPO | One-Pays-the-Other 订单列表 | 见 M59-ACCEPTANCE |
| M60 | Spot OPOCO | OPO + 挂起 OCO 对 | 见 M60-ACCEPTANCE |
| M61 | Spot icebergQty | 冰山单可见切片 | 见 M61-ACCEPTANCE |
| M62 | MAX_NUM_ICEBERG + 架构刷新 | 冰山挂单上限；核心链路/技术栈文档 | 见 M62-ACCEPTANCE |
| M63 | Spot GTD goodTillDate | 限价单到期 EXPIRED | 见 M63-ACCEPTANCE |
| M64 | Spot PUT order amend | 同 orderId 改价/改量 | 见 M64-ACCEPTANCE |
| M65 | Spot myPreventedMatches | STP 防自成交审计查询 | 见 M65-ACCEPTANCE |
| M66 | Spot amend keep-priority | 同价减量保持时间优先 | 见 M66-ACCEPTANCE |
| M67 | Spot amend/keepPriority API | 专用减量接口 + amendments 查询 | 见 M67-ACCEPTANCE |
| M68 | Spot STP DECREMENT | 防自成交双方减量 | 见 M68-ACCEPTANCE |
| M69 | Spot EXPIRED_IN_MATCH | STP 过期状态与 preventedQuantity | 见 M69-ACCEPTANCE |
| M70 | Spot myFilters / MAX_ASSET | 账户过滤器查询与下单校验 | 见 M70-ACCEPTANCE |
| M71 | Spot SOR / usedSor | exchangeInfo sors + POST /sor/order | 见 M71-ACCEPTANCE |
| M72 | Spot apiTradingStatus / apiRestrictions | 账户交易锁与 API 权限投影 | 见 M72-ACCEPTANCE |
| M73 | Spot system/status + capital 充提历史 | 钱包历史与系统状态 | 见 M73-ACCEPTANCE |
| M74 | Spot capital config/address + accountSnapshot | 币种配置/充值地址/账户快照 | 见 M74-ACCEPTANCE |
| M75 | 定时对账 + tradeFee/assetDetail | 对账调度落库与资产费率查询 | 见 M75-ACCEPTANCE |
| M76 | Spot dust/dribblet 小额兑换 | 小额资产→BNB 与兑换日志 | 见 M76-ACCEPTANCE |
| M77 | Spot getUserAsset + address/list | 用户资产查询与充值地址列表 | 见 M77-ACCEPTANCE |
| M78 | Spot Funding 钱包划转 | MAIN↔FUNDING 与划转历史 | 见 M78-ACCEPTANCE |
| M79 | Spot assetDividend 资产分红 | 分红查询与 LOCAL 发放/扣回 | 见 M79-ACCEPTANCE |
| M80 | Spot Convert getQuote/acceptQuote | 闪兑报价成交与订单状态 | 见 M80-ACCEPTANCE |
| M81 | Spot Convert exchangeInfo/tradeFlow | 兑换对信息与成交历史 | 见 M81-ACCEPTANCE |
| M82 | Spot 提现地址白名单 | withdraw address list + LOCAL 闸门 | 见 M82-ACCEPTANCE |
| M83 | Spot capital/withdraw/apply LOCAL | 币安形提现申请（无主网） | 见 M83-ACCEPTANCE |
| M84 | Spot Funding walletType 提现 | withdraw/apply walletType=0/1 | 见 M84-ACCEPTANCE |
| M85 | Spot BNB Burn 偏好 | GET/POST bnbBurn + commission discount | 见 M85-ACCEPTANCE |
| M86 | Spot 提现额度/账户信息/钱包余额 | withdraw/quota + account/info + wallet/balance | 见 M86-ACCEPTANCE |
| M87 | Spot 下架计划 delist-schedule | 日程查询 + 到期 BREAK/撤单 | 见 M87-ACCEPTANCE |
| M88 | Spot VIP 费率 + 复牌 | vipLevel 投影 commission/tradeFee；relist | 见 M88-ACCEPTANCE |
| M89 | Spot 充值历史增强 | includeSource / txId / completeTime / 地址投影 | 见 M89-ACCEPTANCE |
| M90 | Spot 账户状态 + 提现取消 | account/status；withdraw status7 cancel | 见 M90-ACCEPTANCE |
| M91 | Spot VIP 提现额度 + pending 完成 | VIP 倍率 wdQuota；status7→6 complete | 见 M91-ACCEPTANCE |
| M92 | Spot Fast Withdraw Switch | enable/disable + apply 内部划转投影 | 见 M92-ACCEPTANCE |
| M93 | Spot Convert limit 订单 | place/cancel/queryOpenOrders + 冻结成交 | 见 M93-ACCEPTANCE |
| M94 | Spot 充值一键上账 | deposit/credit-apply + arrival 状态机 | 见 M94-ACCEPTANCE |
| M95 | Spot 内部提现门槛 | withdrawInternalMin + Off-chain txId | 见 M95-ACCEPTANCE |
| M96 | Spot Cloud-Mining 账本 | ledger-transfer/cloud-mining queryByPage | 见 M96-ACCEPTANCE |
| M97 | Spot 充值粉尘门槛 | depositDust 闸门（simulate/credit） | 见 M97-ACCEPTANCE |
| M98 | Spot 新币开盘日程 | open-symbol-list + PRE_TRADING→TRADING | 见 M98-ACCEPTANCE |
| M99 | Spot 充值确认数 | minConfirm/unLockConfirm + hisrec 投影 | 见 M99-ACCEPTANCE |
| M100 | Spot dust accountType | dust/dust-btc/dribblet 支持 SPOT|FUNDING | 见 M100-ACCEPTANCE |
| M101 | Spot 提现费/到账时长 | withdrawFee + estimatedArrivalTime 配置化 | 见 M101-ACCEPTANCE |
| M102 | Spot 提现历史增强 | withdrawOrderId 7日窗 + transactionFee 投影 | 见 M102-ACCEPTANCE |
| M103 | Spot 网络 busy/启停 | depositEnable/withdrawEnable/busy 闸门 | 见 M103-ACCEPTANCE |
| M104 | Spot 提现步长 | withdrawIntegerMultiple + denomination + min/max | 见 M104-ACCEPTANCE |
| M105 | Spot 提现 Tag/Memo | withdrawTag/sameAddress + addressTag 闸门 | 见 M105-ACCEPTANCE |
| M106 | Spot 地址/Memo 正则 | addressRegex/memoRegex 格式闸门 | 见 M106-ACCEPTANCE |
| M107 | Spot 充值历史状态补齐 | travelRuleStatus + status 0/2/6 | 见 M107-ACCEPTANCE |
| M108 | Spot 提现历史增强 | addressTag + status 校验 + completeTime | 见 M108-ACCEPTANCE |
| M109 | Spot 充值地址增强 | depositEnable 闸门 + amount + url | 见 M109-ACCEPTANCE |
| M110 | Spot 充值地址列表对齐 | coin 必填 + isDefault 0/1 | 见 M110-ACCEPTANCE |
| M111 | Spot 提现驳回 | Pending Top-Up 7→3 Rejected + 冲正 | 见 M111-ACCEPTANCE |
| M112 | Spot withdrawing 投影 | getall/getUserAsset 真实 status7 汇总 | 见 M112-ACCEPTANCE |
| M113 | Spot asset tags | GET spot/asset/tags + tag OR 过滤 | 见 M113-ACCEPTANCE |
| M114 | Spot 合约地址投影 | getall contractAddress/Url 配置化 | 见 M114-ACCEPTANCE |
| M115 | Spot 网络提示文案 | specialTips/WithdrawTips；移除 resetAddressStatus | 见 M115-ACCEPTANCE |
| M116 | Spot 网络名与法币标志 | networkList.name + isLegalMoney | 见 M116-ACCEPTANCE |
| M117 | Spot getall trading 投影 | TRADING 交易对 base/quote | 见 M117-ACCEPTANCE |
| M118 | Spot assetDetail 充提状态 | depositStatus/withdrawStatus/depositTip | 见 M118-ACCEPTANCE |
| M119 | Spot wallet/balance withdrawing | assetBalances 按钱包投影 status7 | 见 M119-ACCEPTANCE |
| M120 | Spot getall Desc 条件投影 | depositDesc/withdrawDesc 仅禁用时有文案 | 见 M120-ACCEPTANCE |
| M121 | Spot accountSnapshot 估值 | totalAssetOfBtc 同源 dust 汇率 | 见 M121-ACCEPTANCE |
| M122 | Spot get-funding-asset 增强 | withdrawing + needBtcValuation | 见 M122-ACCEPTANCE |
| M123 | Spot dust-convert API | query-convertible-assets + convert | 见 M123-ACCEPTANCE |
| M124 | Spot Convert tradeFlow 限价 | 合并 convert_limit_orders SUCCESS | 见 M124-ACCEPTANCE |
| M125 | Spot convert-transfer | USDT↔USDC 1:1 + queryByPage | 见 M125-ACCEPTANCE |
| M126 | Spot convertible-coins | 稳定币自动兑换偏好 GET/POST | 见 M126-ACCEPTANCE |
| M127 | Spot custody 委托历史 | transfer-history + LOCAL ops seed | 见 M127-ACCEPTANCE |
| M128 | Spot 虚拟子账户充值 | virtualSub + subAddress/subHisrec | 见 M128-ACCEPTANCE |
| M129 | Spot 子账户列表/汇总 | list + spotSummary（BTC 估值） | 见 M129-ACCEPTANCE |
| M130 | Spot 子账户 SPOT 划转 | universalTransfer + transfer history | 见 M130-ACCEPTANCE |
| M131 | Spot 子账户 status/冻结 | status 投影 + LOCAL freeze 闸门 | 见 M131-ACCEPTANCE |
| M132 | Spot 子账户 assets | v3 数值 / v4 字符串 balances | 见 M132-ACCEPTANCE |
| M133 | 合约模拟（延后） | 保证金强平 | 风险场景；现货优先 |
| M134 | 安全压测灾备 | 演练与基线 | 生产准入评审 |
| M135 | Kubernetes 灰度 | 部署恢复 | 回滚演练 |

## 联合设计约束

账本 + OMS + 撮合 + 清算协议在 M0/蓝图阶段锁定；后期变更必须 ADR + 人工评审。

## 里程碑完成定义

同时满足：

1. 业务验收文档  
2. 自动化测试**真实执行**记录  
3. 已知生产债务写入 PROJECT-STATUS  
4. 未通过 ARCH-020 者**不得**标记 production-ready  

## 质量维度

交易正确性 · 资金安全 · 高并发 · 高可用 · 安全 · 工程质量 — 见蓝图第 1 节。
