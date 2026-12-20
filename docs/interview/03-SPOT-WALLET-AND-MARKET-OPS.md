# Spot 钱包 / 市场运营切片手册（M73–M132）

| 属性 | 值 |
|------|-----|
| 版本 | 1.2.1 |
| 日期 | 2026-12-21 |
| 定位 | 里程碑同步的技术文档：核心表、接口、链路、原理 |
| 边界 | 对标 Binance Spot **公开** SAPI；LOCAL 模拟；**不**宣称生产托管就绪 |
| 覆盖 | M73–M132 |

---

## 1. 技术栈（本切片相关）

| 项 | 选型 |
|----|------|
| API | Spring MVC `/api/v1/**`（兼 `/sapi/**` 别名） |
| 持久化 | PostgreSQL + Flyway `V42`–`V50` |
| 金额 | `BigDecimal` / `NUMERIC(36,18)`；禁止 float |
| 鉴权 | JWT；MARKET_DATA 查询可匿名（delist/open-symbol） |
| 限频 | `RateLimitService` LOCAL cap（币安 IP weight 映射） |

---

## 2. 核心架构图（钱包与市场运营）

```mermaid
flowchart TB
  subgraph clients [Clients]
    REST[REST_SAPI_style]
  end

  subgraph wallet [Wallet_Capital]
    CapCfg[CapitalConfigService]
    CapHist[CapitalHistoryService]
    DepCredit[DepositCreditApplyService]
    WdApply[WithdrawApplyService]
    Convert[ConvertService]
    Dust[DustService]
    Cloud[CloudMiningLedgerService]
    SubAcct[SubAccountService]
  end

  subgraph marketops [Market_Ops]
    Delist[DelistScheduleService]
    OpenSym[OpenSymbolListService]
    Catalog[SymbolCatalog]
  end

  LEDGER[(ledger_tx ledger_entry)]
  LIMITS[(capital_network_limits)]
  SYM[(symbols)]
  ARR[(capital_deposit_arrivals)]
  SUB[(sub_accounts)]

  REST --> CapCfg
  REST --> CapHist
  REST --> DepCredit
  REST --> WdApply
  REST --> Convert
  REST --> SubAcct
  REST --> Delist
  REST --> OpenSym
  CapCfg --> LIMITS
  CapCfg --> LEDGER
  CapHist --> LEDGER
  CapHist --> CapCfg
  DepCredit --> ARR
  DepCredit --> LEDGER
  DepCredit --> CapCfg
  WdApply --> LEDGER
  Cloud --> LEDGER
  SubAcct --> SUB
  SubAcct --> LEDGER
  Delist --> SYM
  OpenSym --> SYM
  Catalog --> SYM
```

---

## 3. 核心表

| 表 | 里程碑 | 作用 |
|----|--------|------|
| `capital_network_limits` | M95–M106/M114–M116 | 门槛/fee/busy/tag/contract/tips/network_name；addressRegex 闸门 |
| `assets.is_legal_money` | M116 | getall `isLegalMoney` |
| `symbols` (status) | M117 | getall `trading`：TRADING 对的 base/quote |
| `capital_deposit_arrivals` | M94/M107 | status 0/1/2/6/7/8；7/8 → credit-apply |
| `capital_deposit_addresses` | M74/M77 | LOCAL 确定性充值地址 |
| `spot_delist_schedules` (+ `_symbols`) | M87 | 下架日程；到期 BREAK + 撤单 |
| `spot_open_schedules` (+ `_symbols`) | M98 | 开盘日程；登记 PRE_TRADING → 到期 TRADING |
| `asset_spot_tags` | M113 | Spot 资产标签（MARKET_DATA） |
| `asset_cloud_mining_transfers` | M96 | type 248/249 支付/退款 |
| `convert_limit_orders` | M93 | Convert 限价冻结/成交 |
| `asset_convert_transfers` | M125 | 稳定币 convert-transfer（type 244） |
| `account_convertible_coins` | M126 | 稳定币自动兑换偏好（USDC/TUSD/USDP） |
| `asset_custody_transfers` | M127 | 托管 Delegate/Undelegate 历史 |
| `sub_accounts` | M128 | 虚拟子账户（充值地址/历史） |
| `sub_account_transfers` | M130 | 子账户 SPOT 万能划转 |
| `account_fast_withdraw_switch` | M92 | Fast Withdraw 偏好 |
| `dust_asset_rates` | M76/M121 | dust 兑换与 accountSnapshot `totalAssetOfBtc` |
| `ledger_tx` / `ledger_entry` / `balances` | M2+ | 资金权威（复式） |

---

## 4. 核心接口（对标公开 SAPI）

| 能力 | 路径 | 里程碑 |
|------|------|--------|
| 币种网络配置 | `GET /capital/config/getall` | M74/M95/M97/M99/M101/M103/M105/M106/M112/M114–M117/M120 |
| 用户资产 | `POST /asset/getUserAsset` | M77/M112 |
| 资产详情 | `GET /asset/assetDetail` | M75/M101/M118 |
| 钱包余额 | `GET /asset/wallet/balance` | M86/M119 |
| 账户快照 | `GET /accountSnapshot` | M74/M121 |
| Funding 资产 | `POST /asset/get-funding-asset` | M78/M122 |
| 充值地址 | `GET /capital/deposit/address` | M74/M109 |
| 充值地址列表 | `GET /capital/deposit/address/list` | M77/M109/M110 |
| 网络启停 ops | `POST /ops/capital/network/flags` | M103/M105 |
| 合约地址 ops | `POST /ops/capital/network/contract` | M114 |
| 网络提示 ops | `POST /ops/capital/network/tips` | M115 |
| 网络名/法币 ops | `POST /ops/capital/network/name` · `asset/legal-money` | M116 |
| 充值历史 | `GET /capital/deposit/hisrec` | M73/M89/M94/M99/M107 |
| 一键上账 | `POST /capital/deposit/credit-apply` | M94 |
| 粉尘门槛 | simulate / credit-apply → `DEPOSIT_DUST` | M97 |
| 提现申请/取消/完成/驳回 | withdraw/apply|cancel + ops complete/reject | M83–M91/M111 |
| 提现历史 | `GET /capital/withdraw/history` | M73/M90/M102/M108 |
| Fast Withdraw | enable/disableFastWithdrawSwitch | M92 |
| Convert 限价 | convert/limit/* | M93 |
| Cloud-Mining | ledger-transfer/cloud-mining/queryByPage | M96 |
| dust accountType | dust / dust-btc / dribblet（SPOT\|FUNDING） | M76/M100 |
| Convert tradeFlow | 市价 + 限价 SUCCESS 合并 | M81/M124 |
| convert-transfer | USDT↔USDC 1:1 + queryByPage | M125 |
| convertible-coins | 自动兑换偏好 GET/POST | M126 |
| custody transfer-history | email + Delegate/Undelegate | M127 |
| 虚拟子账户充值 | virtualSub + subAddress/subHisrec | M128 |
| 子账户 list/summary | list + spotSummary BTC | M129 |
| 子账户划转 | universalTransfer SPOT + history | M130 |
| 子账户 status/冻结 | status 投影；LOCAL freeze→DISABLED | M131 |
| 子账户 assets | v3 数值 / v4 字符串 balances | M132 |
| dust-convert | query-convertible-assets + convert | M123 |
| 下架日程 | `GET /spot/delist-schedule` | M87 |
| 开盘日程 | `GET /spot/open-symbol-list` | M98 |
| 资产标签 | `GET /spot/asset/tags` | M113 |

完整目录见 [API-CATALOG](../api/API-CATALOG.md)。

---

## 5. 核心链路

### 5.1 充值入账（含粉尘与确认数字段）

```text
simulateDeposit / credit-apply
  → assertAboveDepositDust（amount ≥ depositDust）
  → ledger.simulateDeposit（复式 + 幂等键）
  → hisrec 投影：confirmTimes = min/min；unlockConfirm = unLockConfirm；travelRuleStatus=0
  → status 过滤：0/1/2/6/7/8（arrival 可 seed 0/2/6/7/8）
```

### 5.2 开盘 / 下架对称闸门

```text
open-symbol-list 登记 → symbols=PRE_TRADING → 下单 SYMBOL_HALTED
  → openTime 到期 → TRADING

delist-schedule 登记 → openTime/delistTime 到期 → BREAK + 撤单解冻
  → 下单 SYMBOL_HALTED；ops/relist → TRADING
```

### 5.3 提现 Pending Top-Up（含 Tag 闸门）

```text
withdraw/apply|simulate
  → assertWithdrawAmount（busy/enable/min/max/step）
  → assertAddressTag（withdrawTag=true → TAG_REQUIRED；false+非空 → TAG_NOT_SUPPORTED）
  → assertAddressFormat（addressRegex / memoRegex → INVALID_ADDRESS / INVALID_ADDRESS_TAG）
  → 冻结/借记 → status7（history：addressTag 投影；completeTime=""）
  → cancel → 冲正入账（豁免 depositDust）→ status1 + completeTime 有值
  → ops/reject → 冲正入账 → status3 + info=REJECTED + completeTime 有值
  → ops/complete → status6 + completeTime 有值
```

### 5.4 Dust accountType（M100）

```text
accountType 缺省/SPOT → SPOT 钱包余额兑换
accountType=FUNDING → FUNDING 钱包余额兑换
accountType=MARGIN → UNSUPPORTED_ACCOUNT_TYPE（延后）
dribblet 按对应 account_id 过滤历史
```

### 5.5 子账户 status / 冻结（M131）

```text
GET status → 投影 isSubUserEnabled / isUserActive / insertTime
  → isMarginEnabled=false；isFutureEnabled=false；mobile=0

ops/freeze email+freeze=true
  → sub_accounts.status=DISABLED；list.isFreeze=true
  → universalTransfer / ops deposit 因 ACTIVE 过滤失败

ops/freeze freeze=false → ACTIVE；划转恢复
```

### 5.6 子账户 assets（M132）

```text
GET /sapi/v3|v4/sub-account/assets?email=
  → 解析子账户 spot_account_id（含 DISABLED）
  → ledger.listBalances + pendingWithdrawingByCoin(status7)
  → v3：数值；v4：字符串；freeze 恒 0
```

---

## 6. 核心原理 / 思想

1. **配置驱动门槛**：粉尘、内部提现、确认数均来自 `capital_network_limits`，禁止硬编码散落。  
2. **历史是投影**：hisrec 不另建「真链」；由 ledger / arrivals 投影 Binance 字段形。  
3. **内部冲正豁免粉尘**：提现 cancel、Cloud-Mining refund 走复式冲正，不得被 depositDust 挡死。  
4. **市场状态与交易闸门一体**：PRE_TRADING/BREAK 统一经 `SymbolCatalog.requireTrading`。  
5. **LOCAL 无主网**：地址合成、确认数字段仅为 API 兼容；真实链上确认状态机未接。  
6. **子账户冻结闸门**：冻结映射 `DISABLED`；资金路径只认 `ACTIVE`，避免旁路入账。

---

## 7. 核心算法（摘要）

| 算法 | 说明 |
|------|------|
| 地址合成 | `SHA-256(accountId:asset:network)` → `LOCAL-{ASSET}-{16hex}` |
| 充值地址闸门 | `assertDepositAllowed` 后签发；`url=local://explorer/{coin}/{address}`；LIGHTNING 需 amount 后仍拒 |
| address/list | `coin` 必填；`isDefault` 为整数 `1`（LOCAL 单地址）；ensure 仅补齐该币 |
| 粉尘闸门 | `amount < depositDust` → `DEPOSIT_DUST`；`dust=0` 关闭 |
| confirmTimes | success → `{min}/{min}`；非 success → `0/{min}` |
| travelRuleStatus | LOCAL 恒为 `0`（无需 Travel Rule / 资金可用） |
| deposit status | 0 pending / 1 success / 2 rejected / 6 credited-locked / 7 wrong / 8 waiting |
| withdrawFee / arrival | 网络限额表驱动；getall 与 assetDetail 同源投影 |
| withdrawOrderId 窗 | 带 orderId → 默认/最大 7 日；否则 90 日 |
| withdraw addressTag | history 投影 apply.address_tag；status 过滤 0/1/2/3/4/6/7 |
| withdraw completeTime | 进行中(0/2/4/7) 空串；终态(1/3/6) 填 applyTime 形 |
| hisrec transactionFee | 非 Fast 投影 withdrawFee；Fast → 0 |
| 网络 busy/启停 | busy→NETWORK_BUSY；depositEnable/withdrawEnable 分别闸门 |
| 提现步长 | amount 须为 withdrawIntegerMultiple 整数倍；并校验 min/max |
| withdrawTag / sameAddress | withdrawTag 驱动 memoRegex；sameAddress 与之镜像；地址 Tag 闸门见上 |
| addressRegex / memoRegex | 非空地址须匹配 LOCAL 地址正则；tag 开启时 memo 须匹配 memoRegex |
| withdrawing 投影 | status=7：getall/getUserAsset 跨 SPOT+FUNDING；wallet/balance 与 get-funding-asset 按钱包账户 |
| asset tags | ENABLED 资产 + tags；`tag` 逗号 OR 过滤；trading 恒 true |
| contractAddress | networkList 投影 DB 合约地址/URL；原生币可为空串 |
| specialTips | DB 配置化；不再投影 resetAddressStatus（币安 2024-04-08 删除） |
| networkList.name / isLegalMoney | network_name 与 assets.is_legal_money 投影 |
| getall trading | 资产为 TRADING 交易对 base/quote 则为 true（下架后可 false） |
| assetDetail 充提状态 | deposit/withdrawStatus 同源网络启停+busy；depositTip 仅暂停时投影 |
| getall Desc | depositDesc/withdrawDesc 仅对应 Enable=false 时有文案；启用为空串 |
| accountSnapshot 估值 | totalAssetOfBtc = Σ(free+locked)×dust to_btc_rate（live 一条） |
| get-funding-asset | Funding withdrawing=status7；needBtcValuation 同源 dust 汇率 |
| dust-convert | query 支持 BNB/BTC 预览；convert 结算仅 BNB（同源 dust 账本） |
| Convert tradeFlow | UNION 市价 `convert_orders` + 限价 SUCCESS；限价 quoteId=`LIMIT:`+orderId |
| convert-transfer | `clientTranId` 幂等；MAIN/CARD；type=244；LOCAL 仅 USDT↔USDC 1:1 |
| convertible-coins | 偏好开关；汇率投影 1；不移动余额 |
| custody 委托 | master 按 email 查历史；ops Delegate/Undelegate 走 ledger sim |
| 虚拟子账户 | master 创建 virtual email；subAddress/subHisrec 映射子 Spot 账户 |
| 子账户汇总 | list 投影 isFreeze；spotSummary 同源 dust BTC 估值 |
| 子账户划转 | SPOT↔SPOT walletTransfer；clientTranId 幂等；history 默认 from=master |
| 子账户冻结 | status DISABLED；划转/入账仅 ACTIVE；margin/futures 状态恒 false |
| 子账户 assets | ledger 余额 + status7 withdrawing；v3 数 / v4 串；冻结仍可查 |
| 开盘/下架 applyDue | 读未 applied 且 time≤now → 改 symbols.status → applied=true |

---

## 8. 代码地图

- [`CapitalConfigService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/CapitalConfigService.java)  
- [`WalletBalanceService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/WalletBalanceService.java)  
- [`AccountSnapshotService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/AccountSnapshotService.java)  
- [`CapitalHistoryService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/CapitalHistoryService.java)  
- [`DepositCreditApplyService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/DepositCreditApplyService.java)  
- [`OpenSymbolListService`](../../backend/exchange-core/src/main/java/com/exchange/core/market/OpenSymbolListService.java)  
- [`SpotAssetTagsService`](../../backend/exchange-core/src/main/java/com/exchange/core/market/SpotAssetTagsService.java)  
- [`DelistScheduleService`](../../backend/exchange-core/src/main/java/com/exchange/core/market/DelistScheduleService.java)  
- [`DustService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/DustService.java)  
- [`ConvertTransferService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/ConvertTransferService.java)  
- [`ConvertibleCoinsService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/ConvertibleCoinsService.java)  
- [`CustodyTransferService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/CustodyTransferService.java)  
- [`SubAccountService`](../../backend/exchange-core/src/main/java/com/exchange/core/wallet/SubAccountService.java)  

---

## 9. 里程碑索引

M73–M132 验收：`docs/development/M7x`–`M132-ACCEPTANCE.md`；总览 [PROJECT-STATUS](../../PROJECT-STATUS.md)。
