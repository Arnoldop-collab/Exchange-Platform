# API 目录（初稿）

> M0 仅健康检查实现；下列为规划接口，未实现不标记为已完成。

## 系统
| Method | Path | 说明 | 状态 |
|--------|------|------|------|
| GET | `/actuator/health` | 健康检查 | M0 |
| GET | `/v3/api-docs` | OpenAPI | M0 |

## Auth
| Method | Path | 说明 | 状态 |
|--------|------|------|------|
| POST | `/api/v1/auth/register` | 注册并返回 JWT + 创建 LOCAL SPOT 账户 | M1 |
| POST | `/api/v1/auth/login` | 登录返回 JWT | M1 |
| GET | `/api/v1/auth/me` | 当前用户资料（需 Bearer） | M1 |
| POST | `/api/v1/auth/refresh` | 轮换 refresh；签发新 access+refresh | M49 |
| POST | `/api/v1/auth/logout` | 吊销 refresh（或 Bearer 下吊销全部） | M49 |
| POST | `/api/v1/apiKeys` | 创建 API Key（JWT；secret 仅一次） | M9 |
| GET | `/api/v1/apiKeys` | 列出 API Key（无 secret） | M9 |
| DELETE | `/api/v1/apiKeys/{id}` | 吊销 | M9 |
| — | 头 `X-MBX-APIKEY` + HMAC | 签名访问私有 REST（与 JWT 并存） | M9 |

## Spot / Orders
| Method | Path | 说明 | 状态 |
|--------|------|------|------|
| GET | `/api/v1/markets` | 交易对列表 | M3 |
| POST | `/api/v1/order` / `/api/v1/orders` | LIMIT/MARKET/… + STP（含 DECREMENT）；可选 `newOrderRespType` ACK/RESULT/FULL | M3/M5/M10/M11/M23/M39/M51/M68 |
| POST | `/api/v1/sor/order` | SOR 下单（LOCAL 单簿：`usedSor` + `workingFloor=EXCHANGE`） | M71 |
| GET | `/api/v1/myAllocations` | SOR 分配成交（LOCAL 暂空列表） | M71 |
| POST | `/api/v1/order/test` | 与下单相同校验；成功返回空对象；不冻结/不成交 | M46 |
| POST | `/api/v1/order/oco` | OCO 双腿下单 | M19 |
| POST | `/api/v1/order/cancelReplace` | 撤旧挂新 | M20 |
| PUT | `/api/v1/order` | 改价/改量（同价减量 keep-priority） | M64/M66 |
| PUT | `/api/v1/order/amend/keepPriority` | 专用同价减量保持时间优先 | M67 |
| GET | `/api/v1/order/amendments` | 查询订单改量审计 | M67 |
| DELETE | `/api/v1/order/{id}` / `/orders/{id}` | 撤单并解冻 | M3/M5 |
| DELETE | `/api/v1/order` | 按 symbol + orderId / origClientOrderId 撤单 | M48 |
| DELETE | `/api/v1/orderList/{id}` | 撤销 OCO 列表 | M19 |
| DELETE | `/api/v1/openOrders` | 撤销挂单（可选 symbol / side / type） | M21/M28/M35 |
| GET | `/api/v1/openOrders` / `/orders/open` | 当前委托（可选 symbol / side / type） | M3/M28/M35 |
| GET | `/api/v1/allOrders` / `/orders` | 历史委托（可选 symbol/orderId/startTime/endTime） | M3/M5/M37 |
| GET | `/api/v1/orders/{id}` | 订单详情 | M3 |
| GET | `/api/v1/order` | 查询委托（symbol + orderId / origClientOrderId） | M47 |
| GET | `/api/v1/myTrades` | 账户成交（symbol/orderId/startTime/endTime/fromId） | M5/M37 |
| GET | `/api/v1/trades` | 同 myTrades 别名 | M5 |
| GET | `/api/v1/orders/{id}/trades` | 订单成交明细 | M5 |
| GET | `/api/v1/myFilters` | 账户相关过滤器（含 MAX_ASSET；必填 symbol） | M70 |

## Assets / Wallet / Ledger
| Method | Path | 说明 | 状态 |
|--------|------|------|------|
| GET | `/api/v1/account` | 账户快照（余额/佣金/权限；可选 omitZeroBalances） | M41 |
| GET | `/api/v1/account/commission` | 按 symbol 佣金费率（standard/special/tax/discount） | M44 |
| GET | `/api/v1/account/apiTradingStatus` | API 交易锁与指标（类 sapi apiTradingStatus） | M72 |
| POST | `/api/v1/account/apiTradingStatus` | LOCAL 设置交易锁（冒烟/风控） | M72 |
| GET | `/api/v1/account/apiRestrictions` | API Key/会话交易权限投影 | M72 |
| GET | `/api/v1/bnbBurn` | Spot/margin BNB Burn 偏好状态 | M85 |
| POST | `/api/v1/bnbBurn` | 切换 spotBNBBurn / interestBNBBurn | M85 |
| GET | `/api/v1/account/info` | VIP 与产品开关（LOCAL 衍生品关闭） | M86 |
| GET | `/api/v1/account/status` | 账户状态 Normal/Lock | M90 |
| POST | `/api/v1/account/enableFastWithdrawSwitch` | 开启 Fast Withdraw（LOCAL 偏好） | M92 |
| POST | `/api/v1/account/disableFastWithdrawSwitch` | 关闭 Fast Withdraw | M92 |
| GET | `/api/v1/ops/account/fastWithdrawSwitch` | LOCAL 读取 Fast Withdraw 状态 | M92 |
| GET | `/api/v1/capital/withdraw/quota` | 24h 提现额度（VIP 倍率） | M86/M91 |
| GET | `/api/v1/capital/contract/convertible-coins` | 稳定币自动兑换偏好查询 | M126 |
| POST | `/api/v1/capital/contract/convertible-coins` | 开关 USDC/TUSD/USDP 自动兑换偏好 | M126 |
| POST | `/api/v1/ops/capital/withdraw/complete` | LOCAL 完成 Pending Top-Up（7→6） | M91 |
| POST | `/api/v1/ops/capital/withdraw/reject` | LOCAL 驳回 Pending Top-Up（7→3 + 冲正） | M111 |
| GET | `/api/v1/asset/wallet/balance` | Spot/Funding 钱包余额；明细 withdrawing=status7 | M86/M119 |
| GET | `/api/v1/spot/delist-schedule` | Spot 交易对下架计划 | M87 |
| POST | `/api/v1/ops/spot/delist-schedule` | LOCAL 登记下架（到期 BREAK+撤单） | M87 |
| GET | `/api/v1/spot/open-symbol-list` | Spot 新币开盘日程 | M98 |
| POST | `/api/v1/ops/spot/open-symbol-list` | LOCAL 登记开盘（到期 PRE_TRADING→TRADING） | M98 |
| GET | `/api/v1/spot/asset/tags` | Spot 资产标签（可选 tag OR 过滤） | M113 |
| POST | `/api/v1/ops/spot/asset/tags` | LOCAL 替换单币 tags | M113 |
| POST | `/api/v1/ops/spot/relist` | LOCAL 复牌（status=TRADING） | M88 |
| POST | `/api/v1/ops/account/vipLevel` | LOCAL 设置 VIP（影响费率投影） | M88 |
| POST | `/api/v1/account/maxAsset` | LOCAL 设置账户 MAX_ASSET（冒烟/风控实验） | M70 |
| GET | `/api/v1/balances` | 可用/冻结余额投影（类 account balances） | M2 |
| POST | `/api/v1/wallet/deposits/simulate` | 模拟充值（复式入账；受 depositDust 约束） | M2/M97 |
| GET | `/api/v1/capital/deposit/hisrec` | 充值历史（travelRuleStatus；status 0/1/2/6/7/8；confirmTimes 等） | M73/M89/M94/M99/M107 |
| POST | `/api/v1/capital/deposit/credit-apply` | 一键上账（过期/错误地址充值） | M94 |
| POST | `/api/v1/ops/capital/deposit/arrival` | LOCAL 播种充值 arrival（status 0/2/6/7/8） | M94/M107 |
| GET | `/api/v1/capital/withdraw/history` | 提现历史（addressTag；status 0/1/2/3/4/6/7；completeTime；fee） | M73/M90/M102/M108 |
| GET | `/api/v1/capital/config/getall` | 币种/网络配置（含 Desc 条件投影/trading/withdrawing 等） | M74–M106/M112/M114–M117/M120 |
| POST | `/api/v1/ops/capital/network/flags` | LOCAL 更新 depositEnable/withdrawEnable/busy/withdrawTag | M103/M105 |
| POST | `/api/v1/ops/capital/network/contract` | LOCAL 更新 contractAddress/contractAddressUrl | M114 |
| POST | `/api/v1/ops/capital/network/tips` | LOCAL 更新 specialTips/specialWithdrawTips | M115 |
| POST | `/api/v1/ops/capital/network/name` | LOCAL 更新 networkList.name | M116 |
| POST | `/api/v1/ops/capital/asset/legal-money` | LOCAL 设置 isLegalMoney | M116 |
| GET | `/api/v1/capital/deposit/address` | 充值地址（url；depositEnable 闸门；可选 amount） | M74/M109 |
| GET | `/api/v1/capital/deposit/address/list` | 充值地址列表（coin 必填；isDefault 0/1；url；ensure） | M77/M109/M110 |
| GET | `/api/v1/accountSnapshot` | 账户快照（LOCAL live SPOT；totalAssetOfBtc） | M74/M121 |
| GET | `/api/v1/system/status` | 系统状态（0 normal / 1 maintenance） | M73 |
| POST | `/api/v1/system/status` | LOCAL 切换维护模式 | M73 |
| POST | `/api/v1/ledger/reservations` | 冻结（幂等） | M2 |
| POST | `/api/v1/ledger/reservations/{id}/release` | 解冻 | M2 |
| POST | `/api/v1/ledger/settle/buy` | 买单结算（验证借贷平衡） | M2 |
| POST | `/api/v1/wallet/withdrawals/simulate` | LOCAL 模拟提现（复式；幂等） | M50 |
| POST | `/api/v1/withdrawals/simulate` | 同上别名 | M50 |

## Market
| Method | Path | 说明 | 状态 |
|--------|------|------|------|
| GET | `/api/v1/ping` | 连通性探测（空对象） | M36 |
| GET | `/api/v1/time` | 服务器时间 `serverTime` | M36 |
| GET | `/api/v1/markets` | 交易对（含 priceTick/qtyStep） | M3/M8 |
| GET | `/api/v1/exchangeInfo` | 币安风格 filters（含 PERCENT_PRICE.avgPriceMins）；可选 `sors` | M8/M24/M27/M38/M71 |
| GET | `/api/v1/ticker` | 滚动窗行情（必填 symbol/symbols；windowSize/type） | M45 |
| GET | `/api/v1/ticker/{symbol}` | Ticker（source 字段） | M6 |
| GET | `/api/v1/ticker/24hr` | 24h Ticker（可选 symbol / symbols JSON 数组） | M6/M33 |
| GET | `/api/v1/ticker/tradingDay` | 交易日行情（必填 symbol 或 symbols；timeZone/type） | M43 |
| GET | `/api/v1/ticker/bookTicker` | 最优买卖价（可选 symbol / symbols；省略=全市场） | M29/M47 |
| GET | `/api/v1/ticker/price` | 最新价（可选 symbol） | M32 |
| GET | `/api/v1/avgPrice?symbol=` | 近 N 分钟成交量加权均价 | M32 |
| GET | `/api/v1/depth?symbol=` | 深度快照 | M6 |
| GET | `/api/v1/trades/public?symbol=` | 公开成交 | M6 |
| GET | `/api/v1/historicalTrades?symbol=` | 历史成交（numeric id / fromId） | M34 |
| GET | `/api/v1/aggTrades?symbol=` | 归集成交（同价同侧合并） | M34 |
| GET | `/api/v1/klines` / `/uiKlines` | K线（含 1M 月线；1m≠1M） | M6/M12/M30/M40 |
| GET | `/api/v1/klines/intervals` | 支持的周期列表 | M12/M30/M40 |
| WS | `/ws/v1/market` | SUBSCRIBE trade/aggTrade/ticker/bookTicker/depth/depthUpdate | M6/M16/M22/M29/M36 |
| POST/PUT/DELETE | `/api/v1/userDataStream` | listenKey 签发/续期/关闭 | M13 |
| WS | `/ws/v1/userData?listenKey=` | 私有 executionReport / 余额 | M13 |
| PUT | `/api/v1/apiKeys/{id}/ipAllowlist` | API Key IP 白名单 | M14 |
| — | 头 `X-MBX-USED-WEIGHT-1M` / `429 Retry-After` | REST 请求权重限频 | M14 |
| GET/POST | `/api/v1/mfa/*` | TOTP setup/enable/disable/status | M15 |
| POST | `/api/v1/mfa/backup-codes/regenerate` | 凭 TOTP 重签一次性备份码 | M42 |
| GET | `/api/v1/mfa/status` | `enabled` + `backupCodesRemaining` | M15/M42 |
| POST | `/api/v1/mfa/enable` | 成功返回 `backupCodes`（仅此一次明文） | M42 |
| POST | `/api/v1/auth/login` | 可选 `totpCode`（6 位 TOTP 或备份码）；开启 MFA 后必填 | M15/M42 |
| POST | `/api/v1/order` | 支持 `STOP_LOSS_LIMIT` / `TAKE_PROFIT_LIMIT` + `stopPrice` | M18 |

## Admin
| Method | Path | 说明 | 状态 |
|--------|------|------|------|
| GET | `/api/v1/admin/audit-logs` | 审计日志（ADMIN/RISK） | M17 |
| GET | `/api/v1/admin/users` | 用户列表 | M17 |
| GET | `/api/v1/admin/orders` | 全站订单只读 | M17 |
| PUT | `/api/v1/admin/users/{id}/status` | 启用/禁用用户（ADMIN） | M17 |
| POST | `/api/v1/admin/reconciliation/run` | 对账并写审计 | M5.1/M17/M75 |
| GET | `/api/v1/admin/reconciliation/latest` | 最近一次对账结果 | M75 |
| POST | `/api/v1/ops/reconciliation/run` | LOCAL 对账并落库 | M5.1/M75 |
| GET | `/api/v1/ops/reconciliation/latest` | LOCAL 最近对账 | M75 |
| GET | `/api/v1/asset/tradeFee` | 交易对 maker/taker 费率 | M75 |
| GET | `/api/v1/asset/assetDetail` | 资产充提能力详情（status/tip/fee/min 同源网络限额） | M75/M101/M118 |
| POST | `/api/v1/asset/dust-btc` | 可兑换小额资产预览（accountType=SPOT\|FUNDING） | M76/M100 |
| POST | `/api/v1/asset/dust` | 小额资产兑换为 BNB（accountType=SPOT\|FUNDING） | M76/M100 |
| POST | `/api/v1/asset/dust-convert/query-convertible-assets` | dust-convert 可兑预览（targetAsset=BNB\|BTC） | M123 |
| POST | `/api/v1/asset/dust-convert/convert` | dust-convert 兑换（LOCAL 结算 BNB） | M123 |
| POST | `/api/v1/asset/convert-transfer` | 稳定币兑换划转（LOCAL USDT↔USDC 1:1） | M125 |
| GET | `/api/v1/asset/convert-transfer/queryByPage` | convert-transfer 历史分页 | M125 |
| GET | `/api/v1/asset/dribblet` | 小额兑换历史（accountType 过滤钱包） | M76/M100 |
| POST | `/api/v1/asset/getUserAsset` | 用户资产（可选 BTC 估值；withdrawing=status7） | M77/M112 |
| POST | `/api/v1/asset/transfer` | Spot↔Funding 划转（MAIN_FUNDING/FUNDING_MAIN） | M78 |
| GET | `/api/v1/asset/transfer` | 划转历史 | M78 |
| POST | `/api/v1/asset/get-funding-asset` | Funding 钱包资产（withdrawing；可选 btcValuation） | M78/M122 |
| GET | `/api/v1/asset/assetDividend` | 资产分红记录 | M79 |
| GET | `/api/v1/asset/ledger-transfer/cloud-mining/queryByPage` | Cloud-Mining 支付/退款历史 | M96 |
| GET | `/api/v1/asset/custody/transfer-history` | 托管委托历史（email 必填） | M127 |
| POST | `/api/v1/ops/asset/custody/transfer` | LOCAL 播种 Delegate/Undelegate | M127 |
| POST | `/api/v1/sub-account/virtualSubAccount` | 创建虚拟子账户（返回 email） | M128 |
| GET | `/api/v1/sub-account/list` | 子账户列表 | M129 |
| GET | `/api/v1/sub-account/status` | 子账户启用/杠杆合约状态投影 | M131 |
| GET | `/api/v1/sub-account/assets` | 子账户资产（v3 数值；兼 `/sapi/v3/...`） | M132 |
| GET | `/api/v1/sapi/v4/sub-account/assets` | 子账户资产（v4 字符串） | M132 |
| POST | `/api/v1/ops/sub-account/freeze` | LOCAL 冻结/解冻子账户 | M131 |
| GET | `/api/v1/sub-account/spotSummary` | 子账户 Spot BTC 资产汇总 | M129 |
| POST | `/api/v1/sub-account/universalTransfer` | 子账户 SPOT↔SPOT 划转（LOCAL） | M130 |
| GET | `/api/v1/sub-account/sub/transfer/history` | 子账户 Spot 划转历史 | M130 |
| GET | `/api/v1/capital/deposit/subAddress` | 子账户充值地址 | M128 |
| GET | `/api/v1/capital/deposit/subHisrec` | 子账户充值历史 | M128 |
| POST | `/api/v1/ops/sub-account/deposit` | LOCAL 子账户模拟入账 | M128 |
| POST | `/api/v1/ops/asset/ledger-transfer/cloud-mining` | LOCAL 播种 Cloud-Mining 248/249 | M96 |
| POST | `/api/v1/ops/asset/dividend` | LOCAL 分红发放/扣回 | M79 |
| POST | `/api/v1/convert/getQuote` | Convert 报价 | M80 |
| POST | `/api/v1/convert/acceptQuote` | 接受 Convert 报价 | M80 |
| GET | `/api/v1/convert/orderStatus` | Convert 订单状态 | M80 |
| GET | `/api/v1/convert/exchangeInfo` | Convert 可兑换币对与限额 | M81 |
| GET | `/api/v1/convert/assetInfo` | Convert 资产精度 | M81 |
| GET | `/api/v1/convert/tradeFlow` | Convert 成交历史（市价 + 限价 SUCCESS；限价 quoteId=`LIMIT:`+orderId） | M81/M124 |
| POST | `/api/v1/convert/limit/placeOrder` | Convert 限价单下单（冻结） | M93 |
| POST | `/api/v1/convert/limit/cancelOrder` | Convert 限价单取消（解冻） | M93 |
| GET | `/api/v1/convert/limit/queryOpenOrders` | Convert 限价未成交单 | M93 |
| POST | `/api/v1/ops/convert/limit/fill` | LOCAL 限价单成交（可 force） | M93 |
| GET | `/api/v1/capital/withdraw/address/list` | 提现地址白名单 | M82 |
| POST | `/api/v1/ops/capital/withdraw/address` | LOCAL 添加提现白名单地址 | M82 |
| DELETE | `/api/v1/ops/capital/withdraw/address` | LOCAL 删除提现白名单地址 | M82 |
| POST | `/api/v1/capital/withdraw/apply` | LOCAL 提现申请（pendingTopUp→status7；无主网） | M83/M84/M90 |
| POST | `/api/v1/capital/withdraw/cancel` | 取消 Pending Top-Up（冲正入账） | M90 |
| POST | `/api/v1/ops/capital/withdraw/complete` | LOCAL 完成 Pending Top-Up（7→6） | M91 |
| POST | `/api/v1/ops/capital/withdraw/reject` | LOCAL 驳回 Pending Top-Up（7→3 + 冲正） | M111 |
| PUT | `/api/v1/admin/symbols/{symbol}` | 交易对配置 | Planned |
