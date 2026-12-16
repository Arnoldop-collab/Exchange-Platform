export type ApiResponse<T> = {
  code: string
  message: string
  traceId: string
  data: T
}

export type UserProfile = {
  userId: string
  email: string
  displayName?: string
  status?: string
  roles?: string[]
  spotAccountId?: string
  mfaEnabled?: boolean
}

export type AuthData = {
  accessToken: string
  tokenType?: string
  expiresInSeconds?: number
  refreshToken?: string
  refreshExpiresInSeconds?: number
  user?: UserProfile
}

export type BalanceRow = {
  assetCode: string
  available: string | number
  frozen: string | number
}

export type OrderView = {
  orderId: number
  clientOrderId: string
  symbol: string
  side: string
  type: string
  timeInForce?: string
  price: string | number
  stopPrice?: string | number | null
  origQty: string | number
  executedQty: string | number
  cummulativeQuoteQty?: string | number
  status: string
  orderListId?: number
}

export type OcoOrderListView = {
  orderListId: number
  listClientOrderId: string
  symbol: string
  contingencyType: string
  listStatus: string
  orders: OrderView[]
}

export type CancelReplaceView = {
  cancelResult: string
  cancelResponse?: OrderView | null
  newOrderResult: string
  newOrderResponse?: OrderView | null
}

export type TradeView = {
  symbol: string
  id: number
  tradeId: string
  orderId: number
  price: string | number
  qty: string | number
  quoteQty: string | number
  commission: string | number
  commissionAsset: string
  time: number
  isBuyer: boolean
  isMaker: boolean
}

export type Ticker = {
  symbol: string
  source?: string
  lastPrice?: string | number | null
  highPrice?: string | number | null
  lowPrice?: string | number | null
  volume?: string | number | null
  priceChangePercent?: string | number | null
}

/** Binance Spot–style best bid/ask */
export type BookTicker = {
  symbol: string
  bidPrice?: string | number | null
  bidQty?: string | number | null
  askPrice?: string | number | null
  askQty?: string | number | null
  lastUpdateId?: number
  source?: string
}

export type Depth = {
  symbol: string
  source?: string
  lastUpdateId?: number
  bids: Array<[string | number, string | number]>
  asks: Array<[string | number, string | number]>
}

export type PublicTrade = {
  id: string
  price: string | number
  qty: string | number
  time: number
  isBuyerMaker: boolean
  source?: string
}

/** Binance-style kline row: openTime, o, h, l, c, volume, quoteVolume, trades */
export type KlineRow = [
  number,
  string,
  string,
  string,
  string,
  string,
  string,
  number,
]
