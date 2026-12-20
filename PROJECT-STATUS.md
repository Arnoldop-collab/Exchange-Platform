# PROJECT-STATUS

| 属性 | 值 |
|------|-----|
| 更新 | 2026-12-18 |
| 定位 | Production-Grade Digital Asset Exchange |
| 总状态 | **功能垂直切片 + P0 部分关闭；未达生产准入** |

---

## 1. 定位声明

- 对标币安**公开** Spot 产品行为与行业工程实践  
- **不**声称复刻币安内部架构或同等生产性能  
- **不**具备真实资金托管上线资格，直至 ARCH-020 与独立安全评审通过  

权威蓝图：[docs/architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md](docs/architecture/PRODUCTION-ARCHITECTURE-BLUEPRINT.md)

---

## 2. 里程碑状态

| 阶段 | 内容 | 功能切片 | 生产门禁 |
|------|------|----------|----------|
| M0 | 架构/骨架/Compose | 完成 | 蓝图/ARCH-009～020 已落盘，待人工评审 |
| M1 | 身份/JWT/账户 | 完成 | 缺 MFA/API Key |
| M2 | 复式账本/冻结 | 完成 | 定时对账 M75；缺冲正工具 |
| M3 | OMS LIMIT GTC | 完成 | 过滤器 M8；IOC/FOK **M10** |
| M4 | 撮合+清算打通 | 完成 | journal/replay **已落地（M4.1）** |
| M5 | 清算补强/myTrades | 完成 | 对账 API **已落地（M5.1）**；缺定时告警 |
| M4.1/M5.1 | P0 债务冲刺 | 完成验收 | 见 `docs/development/M4.1-ACCEPTANCE.md` |
| M6 | 行情 + Outbox | 完成验收 | 见 `docs/development/M6-ACCEPTANCE.md` |
| M7 | 现货交易前端接真 REST/WS | 完成验收 | 见 `docs/development/M7-ACCEPTANCE.md` |
| M8 | 盘前过滤器 + exchangeInfo | 完成验收 | 见 `docs/development/M8-ACCEPTANCE.md` |
| M9 | API Key + HMAC 签名 | 完成验收 | 见 `docs/development/M9-ACCEPTANCE.md` |
| M10 | LIMIT IOC / FOK | 完成验收 | 见 `docs/development/M10-ACCEPTANCE.md` |
| M11 | MARKET + K 线行情 UI | 完成验收 | 见 `docs/development/M11-ACCEPTANCE.md` |
| M12 | quoteOrderQty + 多周期 K 线 | 完成验收 | 见 `docs/development/M12-ACCEPTANCE.md` |
| M13 | 用户私有 WS（listenKey） | 完成验收 | 见 `docs/development/M13-ACCEPTANCE.md` |
| M14 | API Key IP 白名单 + REST 限频 | 完成验收 | 见 `docs/development/M14-ACCEPTANCE.md` |
| M15 | TOTP MFA（二次验证） | 完成验收 | 见 `docs/development/M15-ACCEPTANCE.md` |
| M16 | 深度图 Depth Chart | 完成验收 | 见 `docs/development/M16-ACCEPTANCE.md` |
| M17 | 风控/运营后台审计 | 完成验收 | 见 `docs/development/M17-ACCEPTANCE.md` |
| M18 | STOP_LOSS/TAKE_PROFIT_LIMIT | 完成验收 | 见 `docs/development/M18-ACCEPTANCE.md` |
| M19 | OCO（LIMIT + stop-limit） | 完成验收 | 见 `docs/development/M19-ACCEPTANCE.md` |
| M20 | cancelReplace 改单 | 完成验收 | 见 `docs/development/M20-ACCEPTANCE.md` |
| M21 | 撤销全部挂单 openOrders | 完成验收 | 见 `docs/development/M21-ACCEPTANCE.md` |
| M22 | 增量 depthUpdate | 完成验收 | 见 `docs/development/M22-ACCEPTANCE.md` |
| M23 | GTX / LIMIT_MAKER | 完成验收 | 见 `docs/development/M23-ACCEPTANCE.md` |
| M24 | PERCENT_PRICE 过滤器 | 完成验收 | 见 `docs/development/M24-ACCEPTANCE.md` |
| M25 | MARKET SELL quoteOrderQty | 完成验收 | 见 `docs/development/M25-ACCEPTANCE.md` |
| M26 | STOP_LOSS / TAKE_PROFIT 市价条件单 | 完成验收 | 见 `docs/development/M26-ACCEPTANCE.md` |
| M27 | MAX_NUM_ORDERS / MAX_NUM_ALGO_ORDERS | 完成验收 | 见 `docs/development/M27-ACCEPTANCE.md` |
| M28 | openOrders 按 side 过滤 | 完成验收 | 见 `docs/development/M28-ACCEPTANCE.md` |
| M29 | bookTicker 最优买卖价 | 完成验收 | 见 `docs/development/M29-ACCEPTANCE.md` |
| M30 | K 线周期扩展 | 完成验收 | 见 `docs/development/M30-ACCEPTANCE.md` |
| M31 | STP EXPIRE_MAKER / EXPIRE_BOTH | 完成验收 | 见 `docs/development/M31-ACCEPTANCE.md` |
| M32 | avgPrice / ticker/price | 完成验收 | 见 `docs/development/M32-ACCEPTANCE.md` |
| M33 | ticker/24hr 全市场 | 完成验收 | 见 `docs/development/M33-ACCEPTANCE.md` |
| M34 | aggTrades / historicalTrades | 完成验收 | 见 `docs/development/M34-ACCEPTANCE.md` |
| M35 | openOrders type 过滤 | 完成验收 | 见 `docs/development/M35-ACCEPTANCE.md` |
| M36 | ping/time + @aggTrade | 完成验收 | 见 `docs/development/M36-ACCEPTANCE.md` |
| M37 | allOrders / myTrades 过滤 | 完成验收 | 见 `docs/development/M37-ACCEPTANCE.md` |
| M38 | PERCENT_PRICE avgPriceMins | 完成验收 | 见 `docs/development/M38-ACCEPTANCE.md` |
| M39 | 下单级 STP 模式 | 完成验收 | 见 `docs/development/M39-ACCEPTANCE.md` |
| M40 | K线 1M + uiKlines | 完成验收 | 见 `docs/development/M40-ACCEPTANCE.md` |
| M41 | GET /account | 完成验收 | 见 `docs/development/M41-ACCEPTANCE.md` |
| M42 | MFA 备份码 | 完成验收 | 见 `docs/development/M42-ACCEPTANCE.md` |
| M43 | ticker/tradingDay | 完成验收 | 见 `docs/development/M43-ACCEPTANCE.md` |
| M44 | GET /account/commission | 完成验收 | 见 `docs/development/M44-ACCEPTANCE.md` |
| M45 | GET /ticker 滚动窗 | 完成验收 | 见 `docs/development/M45-ACCEPTANCE.md` |
| M46 | POST /order/test | 完成验收 | 见 `docs/development/M46-ACCEPTANCE.md` |
| M47 | GET /order + bookTicker 批量 | 完成验收 | 见 `docs/development/M47-ACCEPTANCE.md` |
| M48 | DELETE /order 查询撤单 | 完成验收 | 见 `docs/development/M48-ACCEPTANCE.md` |
| M49 | JWT refresh/logout | 完成验收 | 见 `docs/development/M49-ACCEPTANCE.md` |
| M50 | 模拟提现 | 完成验收 | 见 `docs/development/M50-ACCEPTANCE.md` |
| M51 | newOrderRespType | 完成验收 | 见 `docs/development/M51-ACCEPTANCE.md` |
| M52 | GET /rateLimit/order | 完成验收 | 见 `docs/development/M52-ACCEPTANCE.md` |
| M53 | POST /orderList/oto（OTO） | 完成验收 | 见 `docs/development/M53-ACCEPTANCE.md` |
| M54 | POST /orderList/otoco（OTOCO） | 完成验收 | 见 `docs/development/M54-ACCEPTANCE.md` |
| M55 | openOrderList / allOrderList | 完成验收 | 见 `docs/development/M55-ACCEPTANCE.md` |
| M56 | exchangeInfo Spot 能力标志 | 完成验收 | 见 `docs/development/M56-ACCEPTANCE.md` |
| M57 | orderList/oco above/below | 完成验收 | 见 `docs/development/M57-ACCEPTANCE.md` |
| M58 | Spot trailingDelta | 完成验收 | 见 `docs/development/M58-ACCEPTANCE.md` |
| M59 | Spot OPO（One-Pays-the-Other） | 完成验收 | 见 `docs/development/M59-ACCEPTANCE.md` |
| M60 | Spot OPOCO | 完成验收 | 见 `docs/development/M60-ACCEPTANCE.md` |
| M61 | Spot icebergQty | 完成验收 | 见 `docs/development/M61-ACCEPTANCE.md` |
| M62 | MAX_NUM_ICEBERG_ORDERS + 架构文档 | 完成验收 | 见 `docs/development/M62-ACCEPTANCE.md` |
| M63 | Spot GTD goodTillDate | 完成验收 | 见 `docs/development/M63-ACCEPTANCE.md` |
| M64 | Spot PUT order amend | 完成验收 | 见 `docs/development/M64-ACCEPTANCE.md` |
| M65 | Spot myPreventedMatches | 完成验收 | 见 `docs/development/M65-ACCEPTANCE.md` |
| M66 | Spot amend keep-priority | 完成验收 | 见 `docs/development/M66-ACCEPTANCE.md` |
| M67 | Spot amend/keepPriority API | 完成验收 | 见 `docs/development/M67-ACCEPTANCE.md` |
| M68 | Spot STP DECREMENT | 完成验收 | 见 `docs/development/M68-ACCEPTANCE.md` |
| M69 | Spot EXPIRED_IN_MATCH | 完成验收 | 见 `docs/development/M69-ACCEPTANCE.md` |
| M70 | Spot myFilters / MAX_ASSET | 完成验收 | 见 `docs/development/M70-ACCEPTANCE.md` |
| M71 | Spot SOR / usedSor | 完成验收 | 见 `docs/development/M71-ACCEPTANCE.md` |
| M72 | Spot apiTradingStatus / apiRestrictions | 完成验收 | 见 `docs/development/M72-ACCEPTANCE.md` |
| M73 | Spot system/status + capital 充提历史 | 完成验收 | 见 `docs/development/M73-ACCEPTANCE.md` |
| M74 | Spot capital config/address + accountSnapshot | 完成验收 | 见 `docs/development/M74-ACCEPTANCE.md` |
| M75 | 定时对账 + tradeFee/assetDetail | 完成验收 | 见 `docs/development/M75-ACCEPTANCE.md` |
| M76 | Spot dust/dribblet 小额兑换 | 完成验收 | 见 `docs/development/M76-ACCEPTANCE.md` |
| M77 | Spot getUserAsset + address/list | 完成验收 | 见 `docs/development/M77-ACCEPTANCE.md` |
| M78 | Spot Funding 钱包划转 | 完成验收 | 见 `docs/development/M78-ACCEPTANCE.md` |
| M79 | Spot assetDividend 资产分红 | 完成验收 | 见 `docs/development/M79-ACCEPTANCE.md` |
| M80 | Spot Convert getQuote/acceptQuote | 完成验收 | 见 `docs/development/M80-ACCEPTANCE.md` |
| M81 | Spot Convert exchangeInfo/tradeFlow | 完成验收 | 见 `docs/development/M81-ACCEPTANCE.md` |
| M82 | Spot 提现地址白名单 | 完成验收 | 见 `docs/development/M82-ACCEPTANCE.md` |
| M83 | Spot capital/withdraw/apply LOCAL | 完成验收 | 见 `docs/development/M83-ACCEPTANCE.md` |
| M84 | Spot Funding walletType 提现 | 完成验收 | 见 `docs/development/M84-ACCEPTANCE.md` |
| M85 | Spot BNB Burn 偏好 | 完成验收 | 见 `docs/development/M85-ACCEPTANCE.md` |
| M86 | Spot 提现额度/账户信息/钱包余额 | 完成验收 | 见 `docs/development/M86-ACCEPTANCE.md` |
| M87 | Spot 下架计划 delist-schedule | 完成验收 | 见 `docs/development/M87-ACCEPTANCE.md` |
| M88 | Spot VIP 费率 + 复牌 | 完成验收 | 见 `docs/development/M88-ACCEPTANCE.md` |
| M89 | Spot 充值历史增强 | 完成验收 | 见 `docs/development/M89-ACCEPTANCE.md` |
| M90 | Spot 账户状态 + 提现取消 | 完成验收 | 见 `docs/development/M90-ACCEPTANCE.md` |
| M91 | Spot VIP 提现额度 + pending 完成 | 完成验收 | 见 `docs/development/M91-ACCEPTANCE.md` |
| M92 | Spot Fast Withdraw Switch | 完成验收 | 见 `docs/development/M92-ACCEPTANCE.md` |
| M93 | Spot Convert limit 订单 | 完成验收 | 见 `docs/development/M93-ACCEPTANCE.md` |
| M94 | Spot 充值一键上账 | 完成验收 | 见 `docs/development/M94-ACCEPTANCE.md` |
| M95 | Spot 内部提现门槛 | 完成验收 | 见 `docs/development/M95-ACCEPTANCE.md` |
| M96 | Spot Cloud-Mining 账本 | 完成验收 | 见 `docs/development/M96-ACCEPTANCE.md` |
| M97 | Spot 充值粉尘门槛 | 完成验收 | 见 `docs/development/M97-ACCEPTANCE.md` |
| M98 | Spot 新币开盘日程 open-symbol-list | 完成验收 | 见 `docs/development/M98-ACCEPTANCE.md` |
| M99 | Spot 充值确认数 minConfirm/unLockConfirm | 完成验收 | 见 `docs/development/M99-ACCEPTANCE.md` |
| M100 | Spot dust accountType SPOT/FUNDING | 完成验收 | 见 `docs/development/M100-ACCEPTANCE.md` |
| M101 | Spot 提现费/到账时长 withdrawFee | 完成验收 | 见 `docs/development/M101-ACCEPTANCE.md` |
| M102 | Spot 提现历史 withdrawOrderId/fee | 完成验收 | 见 `docs/development/M102-ACCEPTANCE.md` |
| M103 | Spot 网络 busy/启停闸门 | 完成验收 | 见 `docs/development/M103-ACCEPTANCE.md` |
| M104 | Spot 提现步长 withdrawIntegerMultiple | 完成验收 | 见 `docs/development/M104-ACCEPTANCE.md` |
| M105 | Spot 提现 Tag/Memo withdrawTag | 完成验收 | 见 `docs/development/M105-ACCEPTANCE.md` |
| M106 | Spot 地址/Memo 正则 addressRegex | 完成验收 | 见 `docs/development/M106-ACCEPTANCE.md` |
| M107 | Spot 充值历史 travelRuleStatus/状态 | 完成验收 | 见 `docs/development/M107-ACCEPTANCE.md` |
| M108 | Spot 提现历史 addressTag/completeTime | 完成验收 | 见 `docs/development/M108-ACCEPTANCE.md` |
| M109 | Spot 充值地址 depositEnable/url/amount | 完成验收 | 见 `docs/development/M109-ACCEPTANCE.md` |
| M110 | Spot 充值地址列表 coin/isDefault | 完成验收 | 见 `docs/development/M110-ACCEPTANCE.md` |
| M111 | Spot 提现驳回 status 7→3 | 完成验收 | 见 `docs/development/M111-ACCEPTANCE.md` |
| M112 | Spot withdrawing 投影（getall/getUserAsset） | 完成验收 | 见 `docs/development/M112-ACCEPTANCE.md` |
| M113 | Spot asset tags（MARKET_DATA） | 完成验收 | 见 `docs/development/M113-ACCEPTANCE.md` |
| M114 | Spot getall contractAddress/Url | 完成验收 | 见 `docs/development/M114-ACCEPTANCE.md` |
| M115 | Spot specialTips / 移除 resetAddressStatus | 完成验收 | 见 `docs/development/M115-ACCEPTANCE.md` |
| M116 | Spot networkList.name + isLegalMoney | 完成验收 | 见 `docs/development/M116-ACCEPTANCE.md` |
| M117 | Spot getall `trading` 真实投影 | 完成验收 | 见 `docs/development/M117-ACCEPTANCE.md` |
| M118 | Spot assetDetail 充提状态对齐 | 完成验收 | 见 `docs/development/M118-ACCEPTANCE.md` |
| M119 | Spot wallet/balance withdrawing | 完成验收 | 见 `docs/development/M119-ACCEPTANCE.md` |
| M120 | Spot getall depositDesc/withdrawDesc | 完成验收 | 见 `docs/development/M120-ACCEPTANCE.md` |
| M121 | Spot accountSnapshot totalAssetOfBtc | 完成验收 | 见 `docs/development/M121-ACCEPTANCE.md` |
| M122 | Spot get-funding-asset withdrawing/btcValuation | 完成验收 | 见 `docs/development/M122-ACCEPTANCE.md` |
| M123 | Spot dust-convert query/convert | 完成验收 | 见 `docs/development/M123-ACCEPTANCE.md` |
| M124 | Spot Convert tradeFlow 合并限价 SUCCESS | 完成验收 | 见 `docs/development/M124-ACCEPTANCE.md` |
| M125 | Spot convert-transfer USDT↔USDC | 完成验收 | 见 `docs/development/M125-ACCEPTANCE.md` |
| M126 | Spot convertible-coins 自动兑换偏好 | 完成验收 | 见 `docs/development/M126-ACCEPTANCE.md` |
| M127 | Spot custody transfer-history | 完成验收 | 见 `docs/development/M127-ACCEPTANCE.md` |
| M128 | Spot 虚拟子账户 subAddress/subHisrec | 完成验收 | 见 `docs/development/M128-ACCEPTANCE.md` |
| M129 | Spot 子账户 list / spotSummary | 完成验收 | 见 `docs/development/M129-ACCEPTANCE.md` |
| M130 | Spot 子账户 SPOT universalTransfer | 完成验收 | 见 `docs/development/M130-ACCEPTANCE.md` |
| M131 | Spot 子账户 status / 冻结闸门 | 完成验收 | 见 `docs/development/M131-ACCEPTANCE.md` |
| M132 | Spot 子账户 assets v3/v4 | 完成验收 | 见 `docs/development/M132-ACCEPTANCE.md` |
| M133+ | 合约模拟（延后）、secret KMS、K8s/压测 | 未开始 | — |

---

## 3. 生产级债务（优先序）

1. ~~撮合 journal + snapshot + 重放~~ → **已关闭（文件级 LOCAL）**；缺 fsync/多活  
2. ~~账务对账作业~~ → **手动/API + 定时调度落库（M75）**；缺多实例分布式锁与外部告警通道  
3. ~~Outbox + inbox 幂等~~ → **进程内 relay 已落地**；缺 Kafka 投递证明  
4. ~~行情 REST 投影~~ → **M6 已验收**；WS 已实现待专项压测  
5. ~~盘前过滤器核心集（ARCH-015）~~ → **M8/M24/M27/M61/M62 已关闭 PRICE/LOT/MIN_NOTIONAL/PERCENT_PRICE/MAX_NUM_*/ICEBERG_PARTS/MAX_NUM_ICEBERG**；缺独立 risk
6. ~~API Key HMAC（ARCH-016）~~ → **M9 已关闭（LOCAL）**；缺 MFA、IP 白名单、secret KMS、管理审计  
7. ~~交易前端接真接口（M7）~~ → **已关闭（LOCAL 切片）**  
8. ~~quoteOrderQty + 多周期 K 线（M12/M25/M30/M40）~~ → **已关闭 BUY+SELL quoteOrderQty + 扩展 interval（含 1M）**；缺历史回填
9. ~~用户私有 WS（M13）~~ → **已关闭（单机 listenKey）**；缺多实例共享  
10. ~~API Key IP 白名单 + 限频（M14/M52）~~ → **已关闭（单机 REQUEST_WEIGHT + 未成交 ORDERS）**；缺 CIDR / Redis 共享限频 / KMS  
 
11. ~~TOTP MFA（M15/M42）~~ → **已关闭（LOCAL，含备份码）**；缺 secret KMS / 强制策略 / 硬件密钥  
12. ~~深度图（M16）~~ → **已关闭（快照+累计图）**；增量 depthUpdate 见 M22 
13. ~~风控后台审计（M17）~~ → **已关闭（LOCAL bootstrap）**；缺完整审批流 / KMS  
14. ~~条件单（M18/M26/M58）~~ → **已关闭 STOP/TP LIMIT + MARKET + trailingDelta**；缺 OCO 腿 trailing  
15. ~~OCO/OTO/OTOCO/OPO/OPOCO（M19/M53/M54/M59/M60）~~ → **已关闭（LOCAL Spot 切片）**；缺 pegged / 多实例事件总线  
16. ~~cancelReplace / amend / keep-priority API（M20/M64/M66/M67）~~ → **已关闭（LOCAL）**；改价/加量仍 re-place
17. ~~cancel openOrders（M21/M28/M35）~~ → **已关闭（LOCAL，含 side/type）**  
18. ~~depthUpdate（M22）~~ → **已关闭（LOCAL 快照 diff）**；缺推送节流档 / journal 级差分  
19. ~~GTX/LIMIT_MAKER/iceberg/GTD（M23/M61/M62/M63）~~ → **已关闭（LOCAL）**
20. ~~PERCENT_PRICE（M24/M38）~~ → **已关闭（LOCAL，含 avgPriceMins VWAP 参考）**  
21. ~~MARKET SELL quoteOrderQty（M25）~~ → **已关闭（LOCAL）**；缺手续费逆向精确目标  
22. ~~STOP_LOSS/TAKE_PROFIT 市价（M26）~~ → **已关闭（LOCAL）**；trailing 见 M58  
23. ~~MAX_NUM_ORDERS/ALGO/ICEBERG（M27/M61/M62）~~ → **已关闭（LOCAL）**
24. **P2** 压测基线（ARCH-019）与 HA 演练（ARCH-017）  
25. **P2** 托管安全域（ARCH-014）— 真实资金前硬门槛  

---

## 4. 五问评审状态

| 问题 | 文档答案 | 实现进展 | 人工评审 |
|------|----------|----------|----------|
| 账务模型可靠？ | 有 | 对账 API 可跑 | 待确认 |
| 订单撮合协议完整？ | 有 | LIMIT GTC + STP | 待确认 |
| 撮合可恢复？ | 有 | journal/snapshot 单测+E2E | 待确认 |
| 防资金不一致？ | 有 | 同库清算 + Outbox/inbox（进程内 relay） | 待确认 |
| 钱包密钥够用？ | 有 | 仅模拟 | 待确认 |

---

## 5. 知识库

- 面试与架构手册：[docs/interview/](docs/interview/)（对标币安**公开**能力 + 本仓实现；含题库）

## 6. 下一步建议

1. 人工评审 Blueprint / ARCH-001（已含核心技术栈与 LOCAL 下单链路）  
2. **P1** secret KMS / 压测基线  
3. 压测基线（ARCH-019）/ HA 演练（ARCH-017）  
4. 真实资金相关开发保持关闭  

