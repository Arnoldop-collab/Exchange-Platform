import { apiDelete, apiGet, apiPost, apiPut } from './client'
import type {
  AuthData,
  BalanceRow,
  Depth,
  KlineRow,
  CancelReplaceView,
  OcoOrderListView,
  OrderView,
  PublicTrade,
  BookTicker,
  Ticker,
  TradeView,
  UserProfile,
} from './types'

export const exchangeApi = {
  ping() {
    return apiGet<Record<string, never>>('/api/v1/ping')
  },
  serverTime() {
    return apiGet<{ serverTime: number }>('/api/v1/time')
  },
  register(email: string, password: string, displayName: string) {
    return apiPost<AuthData>('/api/v1/auth/register', { email, password, displayName })
  },
  login(email: string, password: string, totpCode?: string) {
    return apiPost<AuthData>('/api/v1/auth/login', {
      email,
      password,
      ...(totpCode ? { totpCode } : {}),
    })
  },
  refresh(refreshToken: string) {
    return apiPost<AuthData>('/api/v1/auth/refresh', { refreshToken })
  },
  logout(refreshToken?: string | null) {
    return apiPost<{ loggedOut: boolean }>(
      '/api/v1/auth/logout',
      refreshToken ? { refreshToken } : {},
    )
  },
  me() {
    return apiGet<UserProfile>('/api/v1/auth/me')
  },
  mfaStatus() {
    return apiGet<{ enabled: boolean; backupCodesRemaining: number }>('/api/v1/mfa/status')
  },
  mfaSetup() {
    return apiPost<{ secret: string; otpauthUri: string; enabled: boolean }>('/api/v1/mfa/setup')
  },
  mfaEnable(totpCode: string) {
    return apiPost<{ enabled: boolean; backupCodes: string[]; hint?: string }>(
      '/api/v1/mfa/enable',
      { totpCode },
    )
  },
  mfaDisable(totpCode: string) {
    return apiPost<{ enabled: boolean }>('/api/v1/mfa/disable', { totpCode })
  },
  mfaRegenerateBackupCodes(totpCode: string) {
    return apiPost<{ backupCodes: string[]; remaining: number }>(
      '/api/v1/mfa/backup-codes/regenerate',
      { totpCode },
    )
  },
  balances() {
    return apiGet<{ balances: BalanceRow[]; accountId: string }>('/api/v1/balances')
  },
  /** Binance Spot–style account snapshot (balances + commission + permissions). */
  account(omitZeroBalances = false) {
    return apiGet<{
      accountType: string
      canTrade: boolean
      canWithdraw: boolean
      canDeposit: boolean
      balances: Array<{ asset: string; free: string; locked: string }>
      commissionRates: { maker: string; taker: string }
      permissions: string[]
      updateTime: number
    }>('/api/v1/account', omitZeroBalances ? { omitZeroBalances: true } : undefined)
  },
  /** Binance Spot–style per-symbol commission rates. */
  accountCommission(symbol: string) {
    return apiGet<{
      symbol: string
      standardCommission: { maker: string; taker: string; buyer: string; seller: string }
      specialCommission: { maker: string; taker: string; buyer: string; seller: string }
      taxCommission: { maker: string; taker: string; buyer: string; seller: string }
      discount: {
        enabledForAccount: boolean
        enabledForSymbol: boolean
        discountAsset: string | null
        discount: string
      }
    }>('/api/v1/account/commission', { symbol })
  },
  simulateDeposit(assetCode: string, amount: string, idempotencyKey: string) {
    return apiPost('/api/v1/wallet/deposits/simulate', { assetCode, amount, idempotencyKey })
  },
  /** LOCAL simulate withdraw (no mainnet). */
  simulateWithdraw(assetCode: string, amount: string, idempotencyKey: string) {
    return apiPost('/api/v1/wallet/withdrawals/simulate', { assetCode, amount, idempotencyKey })
  },
  placeOrder(body: {
    symbol: string
    side: string
    type: string
    tif?: string
    price?: string
    stopPrice?: string
    quantity?: string
    quoteOrderQty?: string
    clientOrderId: string
    selfTradePreventionMode?: string
    newOrderRespType?: 'ACK' | 'RESULT' | 'FULL'
  }) {
    return apiPost<OrderView & { fills?: unknown[]; transactTime?: number }>(
      '/api/v1/order',
      body,
    )
  },
  /** Binance Spot order/test — validate only, no fill / freeze. */
  testOrder(body: {
    symbol: string
    side: string
    type: string
    tif?: string
    price?: string
    stopPrice?: string
    quantity?: string
    quoteOrderQty?: string
    clientOrderId: string
    selfTradePreventionMode?: string
  }) {
    return apiPost<Record<string, never>>('/api/v1/order/test', body)
  },
  placeOco(body: {
    symbol: string
    side: string
    quantity: string
    price: string
    stopPrice: string
    stopLimitPrice: string
    stopLimitType?: string
    listClientOrderId: string
    limitClientOrderId?: string
    stopClientOrderId?: string
  }) {
    return apiPost<OcoOrderListView>('/api/v1/order/oco', body)
  },
  placeOto(body: {
    symbol: string
    listClientOrderId: string
    workingType: string
    workingSide: string
    workingPrice: string
    workingQuantity: string
    workingTimeInForce?: string
    pendingType: string
    pendingSide: string
    pendingPrice: string
    pendingStopPrice?: string
    pendingQuantity: string
    pendingTimeInForce?: string
  }) {
    return apiPost<OcoOrderListView>('/api/v1/orderList/oto', body)
  },
  placeOtoco(body: {
    symbol: string
    listClientOrderId: string
    workingType: string
    workingSide: string
    workingPrice: string
    workingQuantity: string
    workingTimeInForce?: string
    pendingSide: string
    pendingQuantity: string
    pendingAboveType: string
    pendingAbovePrice: string
    pendingAboveTimeInForce?: string
    pendingBelowType?: string
    pendingBelowPrice: string
    pendingBelowStopPrice: string
  }) {
    return apiPost<OcoOrderListView>('/api/v1/orderList/otoco', body)
  },
  cancelOrderList(listId: number) {
    return apiDelete<OcoOrderListView>(`/api/v1/orderList/${listId}`)
  },
  queryOrderList(params: { orderListId?: number; origClientOrderId?: string }) {
    return apiGet<OcoOrderListView>('/api/v1/orderList', params)
  },
  openOrderLists() {
    return apiGet<OcoOrderListView[]>('/api/v1/openOrderList')
  },
  allOrderLists(params?: { fromId?: number; startTime?: number; endTime?: number; limit?: number }) {
    return apiGet<OcoOrderListView[]>('/api/v1/allOrderList', params)
  },
  cancelOrderListByQuery(params: { orderListId?: number; listClientOrderId?: string }) {
    return apiDelete<OcoOrderListView>('/api/v1/orderList', params)
  },
  klines(symbol: string, interval = '1m', limit = 120) {
    return apiGet<KlineRow[]>('/api/v1/klines', { symbol, interval, limit })
  },
  cancelOrder(orderId: number) {
    return apiDelete<OrderView>(`/api/v1/order/${orderId}`)
  },
  /** Binance Spot cancel by query (symbol + orderId and/or origClientOrderId). */
  cancelOrderByQuery(params: {
    symbol: string
    orderId?: number
    origClientOrderId?: string
  }) {
    return apiDelete<OrderView>('/api/v1/order', {
      symbol: params.symbol,
      ...(params.orderId != null ? { orderId: params.orderId } : {}),
      ...(params.origClientOrderId ? { origClientOrderId: params.origClientOrderId } : {}),
    })
  },
  /** Binance Spot query order (symbol + orderId and/or origClientOrderId). */
  queryOrder(params: {
    symbol: string
    orderId?: number
    origClientOrderId?: string
  }) {
    return apiGet<OrderView>('/api/v1/order', {
      symbol: params.symbol,
      ...(params.orderId != null ? { orderId: params.orderId } : {}),
      ...(params.origClientOrderId ? { origClientOrderId: params.origClientOrderId } : {}),
    })
  },
  cancelReplace(body: {
    cancelOrderId?: number
    cancelClientOrderId?: string
    cancelReplaceMode?: string
    symbol: string
    side: string
    type: string
    tif?: string
    price?: string
    stopPrice?: string
    quantity?: string
    quoteOrderQty?: string
    clientOrderId: string
  }) {
    return apiPost<CancelReplaceView>('/api/v1/order/cancelReplace', body)
  },
  openOrders(params?: { symbol?: string; side?: 'BUY' | 'SELL'; type?: string }) {
    const q: Record<string, string | number> = {}
    if (params?.symbol) q.symbol = params.symbol
    if (params?.side) q.side = params.side
    if (params?.type) q.type = params.type
    return apiGet<OrderView[]>('/api/v1/openOrders', Object.keys(q).length ? q : undefined)
  },
  cancelOpenOrders(params?: { symbol?: string; side?: 'BUY' | 'SELL'; type?: string }) {
    const q: Record<string, string | number> = {}
    if (params?.symbol) q.symbol = params.symbol
    if (params?.side) q.side = params.side
    if (params?.type) q.type = params.type
    return apiDelete<OrderView[]>('/api/v1/openOrders', Object.keys(q).length ? q : undefined)
  },
  myTrades(
    symbol: string,
    limit = 50,
    opts?: { orderId?: number; startTime?: number; endTime?: number; fromId?: number },
  ) {
    const q: Record<string, string | number> = { symbol, limit }
    if (opts?.orderId != null) q.orderId = opts.orderId
    if (opts?.startTime != null) q.startTime = opts.startTime
    if (opts?.endTime != null) q.endTime = opts.endTime
    if (opts?.fromId != null) q.fromId = opts.fromId
    return apiGet<TradeView[]>('/api/v1/myTrades', q)
  },
  allOrders(params?: {
    symbol?: string
    orderId?: number
    startTime?: number
    endTime?: number
    limit?: number
  }) {
    const q: Record<string, string | number> = {}
    if (params?.symbol) q.symbol = params.symbol
    if (params?.orderId != null) q.orderId = params.orderId
    if (params?.startTime != null) q.startTime = params.startTime
    if (params?.endTime != null) q.endTime = params.endTime
    if (params?.limit != null) q.limit = params.limit
    return apiGet<OrderView[]>('/api/v1/allOrders', Object.keys(q).length ? q : undefined)
  },
  ticker(symbol: string) {
    return apiGet<Ticker>(`/api/v1/ticker/${symbol}`)
  },
  /** Binance Spot rolling-window ticker (GET /ticker?symbol=&windowSize=). */
  tickerRolling(
    symbol: string,
    opts?: { windowSize?: string; type?: 'FULL' | 'MINI' },
  ) {
    return apiGet<Record<string, string | number>>('/api/v1/ticker', {
      symbol,
      ...(opts?.windowSize ? { windowSize: opts.windowSize } : {}),
      ...(opts?.type ? { type: opts.type } : {}),
    })
  },
  tickerRollingSymbols(
    symbols: string[],
    opts?: { windowSize?: string; type?: 'FULL' | 'MINI' },
  ) {
    const encoded = `[${symbols.map((s) => `"${s}"`).join(',')}]`
    return apiGet<Array<Record<string, string | number>>>('/api/v1/ticker', {
      symbols: encoded,
      ...(opts?.windowSize ? { windowSize: opts.windowSize } : {}),
      ...(opts?.type ? { type: opts.type } : {}),
    })
  },
  /** Single-symbol 24hr ticker. */
  ticker24hr(symbol: string) {
    return apiGet<Ticker>('/api/v1/ticker/24hr', { symbol })
  },
  /** All-market 24hr tickers (Binance array form). */
  ticker24hrAll() {
    return apiGet<Ticker[]>('/api/v1/ticker/24hr')
  },
  ticker24hrSymbols(symbols: string[]) {
    const encoded = `[${symbols.map((s) => `"${s}"`).join(',')}]`
    return apiGet<Ticker[]>('/api/v1/ticker/24hr', { symbols: encoded })
  },
  /** Binance Spot trading-day ticker (timezone-aware day window). */
  tickerTradingDay(
    symbol: string,
    opts?: { timeZone?: string; type?: 'FULL' | 'MINI' },
  ) {
    return apiGet<Record<string, string | number>>('/api/v1/ticker/tradingDay', {
      symbol,
      ...(opts?.timeZone ? { timeZone: opts.timeZone } : {}),
      ...(opts?.type ? { type: opts.type } : {}),
    })
  },
  tickerTradingDaySymbols(
    symbols: string[],
    opts?: { timeZone?: string; type?: 'FULL' | 'MINI' },
  ) {
    const encoded = `[${symbols.map((s) => `"${s}"`).join(',')}]`
    return apiGet<Array<Record<string, string | number>>>('/api/v1/ticker/tradingDay', {
      symbols: encoded,
      ...(opts?.timeZone ? { timeZone: opts.timeZone } : {}),
      ...(opts?.type ? { type: opts.type } : {}),
    })
  },
  bookTicker(symbol: string) {
    return apiGet<BookTicker>('/api/v1/ticker/bookTicker', { symbol })
  },
  bookTickerAll() {
    return apiGet<BookTicker[]>('/api/v1/ticker/bookTicker')
  },
  bookTickerSymbols(symbols: string[]) {
    const encoded = `[${symbols.map((s) => `"${s}"`).join(',')}]`
    return apiGet<BookTicker[]>('/api/v1/ticker/bookTicker', { symbols: encoded })
  },
  avgPrice(symbol: string, mins = 5) {
    return apiGet<{ mins: number; price: string; closeTime: number; symbol?: string }>(
      '/api/v1/avgPrice',
      { symbol, mins },
    )
  },
  tickerPrice(symbol?: string) {
    if (symbol) {
      return apiGet<{ symbol: string; price: string }>('/api/v1/ticker/price', { symbol })
    }
    return apiGet<Array<{ symbol: string; price: string }>>('/api/v1/ticker/price')
  },
  depth(symbol: string, limit = 15) {
    return apiGet<Depth>('/api/v1/depth', { symbol, limit })
  },
  publicTrades(symbol: string, limit = 30) {
    return apiGet<PublicTrade[]>('/api/v1/trades/public', { symbol, limit })
  },
  historicalTrades(symbol: string, limit = 50, fromId?: number) {
    const q: Record<string, string | number> = { symbol, limit }
    if (fromId != null) q.fromId = fromId
    return apiGet<
      Array<{
        id: number
        price: string
        qty: string
        quoteQty: string
        time: number
        isBuyerMaker: boolean
      }>
    >('/api/v1/historicalTrades', q)
  },
  aggTrades(symbol: string, limit = 50) {
    return apiGet<
      Array<{ a: number; p: string; q: string; f: number; l: number; T: number; m: boolean }>
    >('/api/v1/aggTrades', { symbol, limit })
  },
  createUserDataStream() {
    return apiPost<{ listenKey: string; expiresAt: string }>('/api/v1/userDataStream')
  },
  keepaliveUserDataStream(listenKey: string) {
    return apiPut<{ listenKey: string; expiresAt: string }>('/api/v1/userDataStream', { listenKey })
  },
  closeUserDataStream(listenKey: string) {
    return apiDelete<{ listenKey: string; closed: boolean }>('/api/v1/userDataStream', { listenKey })
  },
}
