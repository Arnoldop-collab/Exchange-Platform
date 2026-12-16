import {
  Button,
  Col,
  Form,
  Input,
  InputNumber,
  Row,
  Select,
  Space,
  Table,
  Tag,
  Typography,
  message,
} from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessage } from '../api/client'
import { exchangeApi } from '../api/exchange'
import { DepthChart } from '../components/DepthChart'
import { KlineChart } from '../components/KlineChart'
import { useMarketWs } from '../hooks/useMarketWs'
import { useUserDataWs } from '../hooks/useUserDataWs'
import { useAuthStore } from '../store/authStore'
import { toNum } from '../utils/depthMath'
import { clientOrderId, fmtNum } from '../utils/format'

const SYMBOL = 'BTCUSDT'

export function TradePage() {
  const { t, i18n } = useTranslation()
  const email = useAuthStore((s) => s.email)
  const logout = useAuthStore((s) => s.logout)
  const qc = useQueryClient()
  const [side, setSide] = useState<'BUY' | 'SELL'>('BUY')
  const [orderType, setOrderType] = useState<
    | 'LIMIT'
    | 'LIMIT_MAKER'
    | 'MARKET'
    | 'STOP_LOSS'
    | 'TAKE_PROFIT'
    | 'STOP_LOSS_LIMIT'
    | 'TAKE_PROFIT_LIMIT'
    | 'OCO'
    | 'OTO'
    | 'OTOCO'
  >('LIMIT')
  const [ocoStopType, setOcoStopType] = useState<'STOP_LOSS_LIMIT' | 'TAKE_PROFIT_LIMIT'>('STOP_LOSS_LIMIT')
  const [tif, setTif] = useState<'GTC' | 'IOC' | 'FOK' | 'GTX'>('GTC')
  const [interval, setInterval] = useState<
    '1m' | '3m' | '5m' | '15m' | '30m' | '1h' | '2h' | '4h' | '1d' | '1w' | '1M'
  >('1m')
  const [marketMode, setMarketMode] = useState<'BASE' | 'QUOTE'>('BASE')
  const loggedIn = Boolean(email)
  useMarketWs(SYMBOL, true)
  useUserDataWs(loggedIn)

  const tickerQ = useQuery({
    queryKey: ['ticker', SYMBOL],
    queryFn: () => exchangeApi.ticker(SYMBOL),
    refetchInterval: 5000,
  })
  const bookTickerQ = useQuery({
    queryKey: ['bookTicker', SYMBOL],
    queryFn: () => exchangeApi.bookTicker(SYMBOL),
    refetchInterval: 5000,
  })
  const avgPriceQ = useQuery({
    queryKey: ['avgPrice', SYMBOL],
    queryFn: () => exchangeApi.avgPrice(SYMBOL, 5),
    refetchInterval: 10000,
    retry: false,
  })
  const tickers24hrQ = useQuery({
    queryKey: ['ticker24hr', 'all'],
    queryFn: () => exchangeApi.ticker24hrAll(),
    refetchInterval: 15000,
  })
  const serverTimeQ = useQuery({
    queryKey: ['serverTime'],
    queryFn: () => exchangeApi.serverTime(),
    refetchInterval: 10000,
  })
  const klineQ = useQuery({
    queryKey: ['klines', SYMBOL, interval],
    queryFn: () => exchangeApi.klines(SYMBOL, interval, 120),
    refetchInterval: 10000,
  })
  const depthQ = useQuery({
    queryKey: ['depth', SYMBOL],
    queryFn: () => exchangeApi.depth(SYMBOL, 40),
    refetchInterval: 5000,
  })
  const publicQ = useQuery({
    queryKey: ['publicTrades', SYMBOL],
    queryFn: () => exchangeApi.publicTrades(SYMBOL, 20),
    refetchInterval: 4000,
  })
  const balQ = useQuery({
    queryKey: ['balances'],
    queryFn: () => exchangeApi.balances(),
    refetchInterval: 4000,
  })
  const openQ = useQuery({
    queryKey: ['openOrders'],
    queryFn: () => exchangeApi.openOrders(),
    refetchInterval: 3000,
  })
  const myTradesQ = useQuery({
    queryKey: ['myTrades', SYMBOL],
    queryFn: () => exchangeApi.myTrades(SYMBOL, 30),
    refetchInterval: 5000,
  })

  const invalidateTrade = async () => {
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['openOrders'] }),
      qc.invalidateQueries({ queryKey: ['balances'] }),
      qc.invalidateQueries({ queryKey: ['myTrades', SYMBOL] }),
      qc.invalidateQueries({ queryKey: ['depth', SYMBOL] }),
      qc.invalidateQueries({ queryKey: ['ticker', SYMBOL] }),
      qc.invalidateQueries({ queryKey: ['publicTrades', SYMBOL] }),
      qc.invalidateQueries({ queryKey: ['klines', SYMBOL] }),
    ])
  }

  const placeMut = useMutation({
    mutationFn: exchangeApi.placeOrder,
    onSuccess: async () => {
      message.success(t('orderPlaced'))
      await invalidateTrade()
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const placeOtoMut = useMutation({
    mutationFn: exchangeApi.placeOto,
    onSuccess: async () => {
      message.success(t('orderPlaced'))
      await invalidateTrade()
    },
    onError: (e) => message.error(errorMessage(e)),
  })
  const placeOtocoMut = useMutation({
    mutationFn: exchangeApi.placeOtoco,
    onSuccess: async () => {
      message.success(t('orderPlaced'))
      await invalidateTrade()
    },
    onError: (e) => message.error(errorMessage(e)),
  })
  const placeOcoMut = useMutation({
    mutationFn: exchangeApi.placeOco,
    onSuccess: async () => {
      message.success(t('orderPlaced'))
      await invalidateTrade()
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const cancelMut = useMutation({
    mutationFn: (id: number) => exchangeApi.cancelOrder(id),
    onSuccess: async () => {
      message.success(t('orderCanceled'))
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['openOrders'] }),
        qc.invalidateQueries({ queryKey: ['balances'] }),
      ])
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const replaceMut = useMutation({
    mutationFn: exchangeApi.cancelReplace,
    onSuccess: async () => {
      message.success('Replaced')
      await invalidateTrade()
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const cancelAllMut = useMutation({
    mutationFn: (filter?: { side?: 'BUY' | 'SELL'; type?: string }) =>
      exchangeApi.cancelOpenOrders({
        symbol: SYMBOL,
        ...(filter?.side ? { side: filter.side } : {}),
        ...(filter?.type ? { type: filter.type } : {}),
      }),
    onSuccess: async (rows) => {
      message.success(`Canceled ${rows?.length ?? 0}`)
      await invalidateTrade()
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const depositMut = useMutation({
    mutationFn: (v: { assetCode: string; amount: string }) =>
      exchangeApi.simulateDeposit(v.assetCode, v.amount, clientOrderId('dep')),
    onSuccess: async () => {
      message.success(t('depositOk'))
      await qc.invalidateQueries({ queryKey: ['balances'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })
  const withdrawMut = useMutation({
    mutationFn: (v: { assetCode: string; amount: string }) =>
      exchangeApi.simulateWithdraw(v.assetCode, v.amount, clientOrderId('wd')),
    onSuccess: async () => {
      message.success(t('withdrawOk'))
      await qc.invalidateQueries({ queryKey: ['balances'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const mfaQ = useQuery({
    queryKey: ['mfaStatus'],
    queryFn: () => exchangeApi.mfaStatus(),
    enabled: loggedIn,
  })
  const [mfaSecret, setMfaSecret] = useState<string | null>(null)
  const [mfaBackupCodes, setMfaBackupCodes] = useState<string[] | null>(null)
  const mfaSetupMut = useMutation({
    mutationFn: () => exchangeApi.mfaSetup(),
    onSuccess: (d) => {
      setMfaSecret(d.secret)
      message.info(t('mfaSecretHint'))
    },
    onError: (e) => message.error(errorMessage(e)),
  })
  const mfaEnableMut = useMutation({
    mutationFn: (totpCode: string) => exchangeApi.mfaEnable(totpCode),
    onSuccess: async (d) => {
      setMfaSecret(null)
      setMfaBackupCodes(d.backupCodes ?? null)
      message.success(t('mfaEnabledOk'))
      await qc.invalidateQueries({ queryKey: ['mfaStatus'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })
  const mfaDisableMut = useMutation({
    mutationFn: (totpCode: string) => exchangeApi.mfaDisable(totpCode),
    onSuccess: async () => {
      setMfaBackupCodes(null)
      message.success(t('mfaDisabledOk'))
      await qc.invalidateQueries({ queryKey: ['mfaStatus'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })
  const mfaRegenMut = useMutation({
    mutationFn: (totpCode: string) => exchangeApi.mfaRegenerateBackupCodes(totpCode),
    onSuccess: async (d) => {
      setMfaBackupCodes(d.backupCodes ?? null)
      message.success(t('mfaRegenOk'))
      await qc.invalidateQueries({ queryKey: ['mfaStatus'] })
    },
    onError: (e) => message.error(errorMessage(e)),
  })

  const last = tickerQ.data?.lastPrice
  const asksRaw = depthQ.data?.asks ?? []
  const bids = depthQ.data?.bids ?? []
  const asks = useMemo(() => [...asksRaw].reverse(), [asksRaw])
  const maxAskQty = useMemo(
    () => asksRaw.reduce((m, [, q]) => Math.max(m, toNum(q)), 0) || 1,
    [asksRaw],
  )
  const maxBidQty = useMemo(
    () => bids.reduce((m, [, q]) => Math.max(m, toNum(q)), 0) || 1,
    [bids],
  )

  return (
    <div className="trade-shell">
      <header className="trade-header">
        <Space size="large">
          <Typography.Title level={4} className="brand">
            {t('appName')}
          </Typography.Title>
          <Tag color="gold">LOCAL</Tag>
          <div className="ticker-strip">
            <span>
              <span className="label">{SYMBOL}</span>
              <b>{fmtNum(last, 2)}</b>
            </span>
            <span>
              <span className="label">Bid</span>
              {fmtNum(bookTickerQ.data?.bidPrice, 2)}
            </span>
            <span>
              <span className="label">Ask</span>
              {fmtNum(bookTickerQ.data?.askPrice, 2)}
            </span>
            <span>
              <span className="label">Avg5m</span>
              {avgPriceQ.data?.price != null ? fmtNum(avgPriceQ.data.price, 2) : '—'}
            </span>
            <span>
              <span className="label">24h%</span>
              {fmtNum(tickerQ.data?.priceChangePercent, 2)}%
            </span>
            <span>
              <span className="label">Vol</span>
              {fmtNum(tickerQ.data?.volume, 4)}
            </span>
            <span>
              <span className="label">{t('source')}</span>
              {tickerQ.data?.source ?? '—'}
            </span>
            <span>
              <span className="label">Mkts</span>
              {Array.isArray(tickers24hrQ.data) ? tickers24hrQ.data.length : '—'}
            </span>
            <span>
              <span className="label">Srv</span>
              {serverTimeQ.data?.serverTime
                ? new Date(serverTimeQ.data.serverTime).toISOString().slice(11, 19)
                : '—'}
            </span>
          </div>
        </Space>
        <Space>
          <Select
            size="small"
            value={i18n.language}
            style={{ width: 100 }}
            options={[
              { value: 'en-US', label: 'EN' },
              { value: 'zh-CN', label: '简中' },
              { value: 'zh-TW', label: '繁中' },
            ]}
            onChange={(lng) => void i18n.changeLanguage(lng)}
          />
          <Typography.Text type="secondary">{email}</Typography.Text>
          {loggedIn ? (
            <Tag color={mfaQ.data?.enabled ? 'green' : 'default'}>
              {mfaQ.data?.enabled ? t('mfaOn') : t('mfaOff')}
            </Tag>
          ) : null}
          <Button onClick={logout}>{t('logout')}</Button>
        </Space>
      </header>

      <Row gutter={[12, 12]} style={{ marginBottom: 12 }}>
        <Col xs={24} lg={14}>
          <section className="panel">
            <Space style={{ width: '100%', justifyContent: 'space-between', marginBottom: 8 }}>
              <Typography.Text className="panel-title" style={{ marginBottom: 0 }}>
                Kline
              </Typography.Text>
              <Select
                size="small"
                value={interval}
                style={{ width: 90 }}
                options={[
                  { value: '1m', label: '1m' },
                  { value: '3m', label: '3m' },
                  { value: '5m', label: '5m' },
                  { value: '15m', label: '15m' },
                  { value: '30m', label: '30m' },
                  { value: '1h', label: '1h' },
                  { value: '2h', label: '2h' },
                  { value: '4h', label: '4h' },
                  { value: '1d', label: '1d' },
                  { value: '1w', label: '1w' },
                  { value: '1M', label: '1M' },
                ]}
                onChange={(v) => setInterval(v)}
              />
            </Space>
            <KlineChart symbol={SYMBOL} interval={interval} rows={klineQ.data} />
          </section>
        </Col>
        <Col xs={24} lg={10}>
          <section className="panel">
            <Typography.Text className="panel-title">{t('depthChart')}</Typography.Text>
            <DepthChart symbol={SYMBOL} bids={bids} asks={asksRaw} />
          </section>
        </Col>
      </Row>

      <Row gutter={[12, 12]} className="trade-grid">
        <Col xs={24} lg={6}>
          <section className="panel">
            <Typography.Text className="panel-title">{t('orderBook')}</Typography.Text>
            <div className="ob-head">
              <span>{t('price')}</span>
              <span>{t('qty')}</span>
            </div>
            <div className="ob-asks">
              {asks.slice(0, 12).map(([p, q]) => (
                <div key={`a-${p}`} className="ob-row ask">
                  <span
                    className="ob-bar"
                    style={{ width: `${Math.min(100, (toNum(q) / maxAskQty) * 100)}%` }}
                  />
                  <span>{fmtNum(p, 2)}</span>
                  <span>{fmtNum(q, 6)}</span>
                </div>
              ))}
            </div>
            <div className="ob-mid">{fmtNum(last, 2)}</div>
            <div className="ob-bids">
              {bids.slice(0, 12).map(([p, q]) => (
                <div key={`b-${p}`} className="ob-row bid">
                  <span
                    className="ob-bar"
                    style={{ width: `${Math.min(100, (toNum(q) / maxBidQty) * 100)}%` }}
                  />
                  <span>{fmtNum(p, 2)}</span>
                  <span>{fmtNum(q, 6)}</span>
                </div>
              ))}
            </div>
          </section>
        </Col>

        <Col xs={24} lg={10}>
          <section className="panel">
            <Typography.Text className="panel-title">{t('placeOrder')}</Typography.Text>
            <Space style={{ marginBottom: 12 }} wrap>
              <Button type={side === 'BUY' ? 'primary' : 'default'} onClick={() => setSide('BUY')}>
                {t('buy')}
              </Button>
              <Button danger={side === 'SELL'} type={side === 'SELL' ? 'primary' : 'default'} onClick={() => setSide('SELL')}>
                {t('sell')}
              </Button>
              <Select
                value={orderType}
                style={{ width: 170 }}
                options={[
                  { value: 'LIMIT', label: 'LIMIT' },
                  { value: 'LIMIT_MAKER', label: 'LIMIT_MAKER' },
                  { value: 'MARKET', label: 'MARKET' },
                  { value: 'STOP_LOSS', label: 'STOP_LOSS' },
                  { value: 'TAKE_PROFIT', label: 'TAKE_PROFIT' },
                  { value: 'STOP_LOSS_LIMIT', label: 'STOP_LOSS_LIMIT' },
                  { value: 'TAKE_PROFIT_LIMIT', label: 'TAKE_PROFIT_LIMIT' },
                  { value: 'OCO', label: 'OCO' },
                  { value: 'OTO', label: 'OTO' },
                  { value: 'OTOCO', label: 'OTOCO' },
                ]}
                onChange={(v) => {
                  setOrderType(v)
                  if (v === 'LIMIT_MAKER') setTif('GTX')
                }}
              />
              {orderType === 'LIMIT' ? (
                <Select
                  value={tif}
                  style={{ width: 100 }}
                  options={[
                    { value: 'GTC', label: 'GTC' },
                    { value: 'IOC', label: 'IOC' },
                    { value: 'FOK', label: 'FOK' },
                    { value: 'GTX', label: 'GTX' },
                  ]}
                  onChange={(v) => setTif(v)}
                />
              ) : orderType === 'MARKET' ? (
                <Select
                  value={marketMode}
                  style={{ width: 120 }}
                  options={[
                    { value: 'BASE', label: 'by qty' },
                    { value: 'QUOTE', label: 'by quote' },
                  ]}
                  onChange={(v) => setMarketMode(v)}
                />
              ) : orderType === 'OCO' ? (
                <Select
                  value={ocoStopType}
                  style={{ width: 170 }}
                  options={[
                    { value: 'STOP_LOSS_LIMIT', label: 'stop: SL' },
                    { value: 'TAKE_PROFIT_LIMIT', label: 'stop: TP' },
                  ]}
                  onChange={(v) => setOcoStopType(v)}
                />
              ) : null}
            </Space>
            <Form
              layout="vertical"
              initialValues={{
                price: 50000,
                pendingPrice: 52000,
                pendingAbovePrice: 52000,
                pendingBelowStopPrice: 48000,
                pendingBelowPrice: 47500,
                stopPrice: 49000,
                stopLimitPrice: 48500,
                quantity: 0.01,
                quoteOrderQty: 1000,
              }}
              onFinish={(v) => {
                if (orderType === 'OCO') {
                  const listId = clientOrderId('oco')
                  placeOcoMut.mutate({
                    symbol: SYMBOL,
                    side,
                    quantity: String(v.quantity),
                    price: String(v.price),
                    stopPrice: String(v.stopPrice),
                    stopLimitPrice: String(v.stopLimitPrice),
                    stopLimitType: ocoStopType,
                    listClientOrderId: listId,
                  })
                  return
                }
                if (orderType === 'OTO') {
                  const listId = clientOrderId('oto')
                  const pendingSide = side === 'BUY' ? 'SELL' : 'BUY'
                  placeOtoMut.mutate({
                    symbol: SYMBOL,
                    listClientOrderId: listId,
                    workingType: 'LIMIT',
                    workingSide: side,
                    workingPrice: String(v.price),
                    workingQuantity: String(v.quantity),
                    workingTimeInForce: 'GTC',
                    pendingType: 'LIMIT',
                    pendingSide,
                    pendingPrice: String(v.pendingPrice),
                    pendingQuantity: String(v.quantity),
                    pendingTimeInForce: 'GTC',
                  })
                  return
                }
                if (orderType === 'OTOCO') {
                  const listId = clientOrderId('otoco')
                  const pendingSide = side === 'BUY' ? 'SELL' : 'BUY'
                  placeOtocoMut.mutate({
                    symbol: SYMBOL,
                    listClientOrderId: listId,
                    workingType: 'LIMIT',
                    workingSide: side,
                    workingPrice: String(v.price),
                    workingQuantity: String(v.quantity),
                    workingTimeInForce: 'GTC',
                    pendingSide,
                    pendingQuantity: String(v.quantity),
                    pendingAboveType: 'LIMIT',
                    pendingAbovePrice: String(v.pendingAbovePrice),
                    pendingAboveTimeInForce: 'GTC',
                    pendingBelowType: 'STOP_LOSS_LIMIT',
                    pendingBelowStopPrice: String(v.pendingBelowStopPrice),
                    pendingBelowPrice: String(v.pendingBelowPrice),
                  })
                  return
                }
                const byQuote = orderType === 'MARKET' && marketMode === 'QUOTE'
                const stopLimit =
                  orderType === 'STOP_LOSS_LIMIT' || orderType === 'TAKE_PROFIT_LIMIT'
                const stopMarket = orderType === 'STOP_LOSS' || orderType === 'TAKE_PROFIT'
                const maker = orderType === 'LIMIT_MAKER'
                placeMut.mutate({
                  symbol: SYMBOL,
                  side,
                  type: orderType,
                  tif:
                    orderType === 'MARKET' || stopMarket
                      ? 'IOC'
                      : maker
                        ? 'GTX'
                        : stopLimit
                          ? 'GTC'
                          : tif,
                  ...(orderType === 'LIMIT' || maker || stopLimit ? { price: String(v.price) } : {}),
                  ...(stopLimit || stopMarket ? { stopPrice: String(v.stopPrice) } : {}),
                  ...(byQuote
                    ? { quoteOrderQty: String(v.quoteOrderQty) }
                    : { quantity: String(v.quantity) }),
                  clientOrderId: clientOrderId(side.toLowerCase()),
                })
              }}
            >
              {orderType === 'LIMIT' ||
              orderType === 'LIMIT_MAKER' ||
              orderType === 'STOP_LOSS_LIMIT' ||
              orderType === 'TAKE_PROFIT_LIMIT' ||
              orderType === 'OCO' ||
              orderType === 'OTO' ||
              orderType === 'OTOCO' ? (
                <Form.Item
                  name="price"
                  label={orderType === 'OCO' || orderType === 'OTO' || orderType === 'OTOCO' ? 'Working / limit price' : t('price')}
                  rules={[{ required: true }]}
                >
                  <InputNumber style={{ width: '100%' }} min={0} step={1} />
                </Form.Item>
              ) : null}
              {orderType === 'OTO' ? (
                <Form.Item name="pendingPrice" label="Pending limit price" rules={[{ required: true }]}>
                  <InputNumber style={{ width: '100%' }} min={0} step={1} />
                </Form.Item>
              ) : null}
              {orderType === 'OTOCO' ? (
                <>
                  <Form.Item name="pendingAbovePrice" label="Pending above price" rules={[{ required: true }]}>
                    <InputNumber style={{ width: '100%' }} min={0} step={1} />
                  </Form.Item>
                  <Form.Item name="pendingBelowStopPrice" label="Pending below stop" rules={[{ required: true }]}>
                    <InputNumber style={{ width: '100%' }} min={0} step={1} />
                  </Form.Item>
                  <Form.Item name="pendingBelowPrice" label="Pending below limit" rules={[{ required: true }]}>
                    <InputNumber style={{ width: '100%' }} min={0} step={1} />
                  </Form.Item>
                </>
              ) : null}
              {orderType === 'STOP_LOSS' ||
              orderType === 'TAKE_PROFIT' ||
              orderType === 'STOP_LOSS_LIMIT' ||
              orderType === 'TAKE_PROFIT_LIMIT' ||
              orderType === 'OCO' ? (
                <Form.Item name="stopPrice" label={t('stopPrice')} rules={[{ required: true }]}>
                  <InputNumber style={{ width: '100%' }} min={0} step={1} />
                </Form.Item>
              ) : null}
              {orderType === 'OCO' ? (
                <Form.Item name="stopLimitPrice" label="Stop limit price" rules={[{ required: true }]}>
                  <InputNumber style={{ width: '100%' }} min={0} step={1} />
                </Form.Item>
              ) : null}
              {orderType === 'MARKET' && marketMode === 'QUOTE' ? (
                <Form.Item name="quoteOrderQty" label="Quote (USDT)" rules={[{ required: true }]}>
                  <InputNumber style={{ width: '100%' }} min={0} step={1} />
                </Form.Item>
              ) : (
                <Form.Item name="quantity" label={t('qty')} rules={[{ required: true }]}>
                  <InputNumber style={{ width: '100%' }} min={0} step={0.001} />
                </Form.Item>
              )}
              <Button
                type="primary"
                htmlType="submit"
                block
                loading={placeMut.isPending || placeOcoMut.isPending || placeOtoMut.isPending || placeOtocoMut.isPending}
                danger={side === 'SELL'}
              >
                {side === 'BUY' ? t('buy') : t('sell')} {SYMBOL} {orderType}
              </Button>
            </Form>
          </section>

          <section className="panel" style={{ marginTop: 12 }}>
            <Typography.Text className="panel-title">{t('balances')}</Typography.Text>
            <Table
              size="small"
              pagination={false}
              rowKey="assetCode"
              dataSource={balQ.data?.balances ?? []}
              columns={[
                { title: t('asset'), dataIndex: 'assetCode' },
                { title: t('available'), dataIndex: 'available', render: (v) => fmtNum(v, 8) },
                { title: t('frozen'), dataIndex: 'frozen', render: (v) => fmtNum(v, 8) },
              ]}
            />
            <Form
              layout="inline"
              style={{ marginTop: 12 }}
              initialValues={{ assetCode: 'USDT', amount: '10000' }}
              onFinish={(v) => depositMut.mutate({ assetCode: v.assetCode, amount: String(v.amount) })}
            >
              <Form.Item name="assetCode" rules={[{ required: true }]}>
                <Select
                  style={{ width: 100 }}
                  options={[
                    { value: 'USDT', label: 'USDT' },
                    { value: 'BTC', label: 'BTC' },
                  ]}
                />
              </Form.Item>
              <Form.Item name="amount" rules={[{ required: true }]}>
                <Input style={{ width: 120 }} />
              </Form.Item>
              <Button htmlType="submit" loading={depositMut.isPending}>
                {t('simulateDeposit')}
              </Button>
            </Form>
            <Form
              layout="inline"
              style={{ marginTop: 8 }}
              initialValues={{ assetCode: 'USDT', amount: '100' }}
              onFinish={(v) => withdrawMut.mutate({ assetCode: v.assetCode, amount: String(v.amount) })}
            >
              <Form.Item name="assetCode" rules={[{ required: true }]}>
                <Select
                  style={{ width: 100 }}
                  options={[
                    { value: 'USDT', label: 'USDT' },
                    { value: 'BTC', label: 'BTC' },
                  ]}
                />
              </Form.Item>
              <Form.Item name="amount" rules={[{ required: true }]}>
                <Input style={{ width: 120 }} />
              </Form.Item>
              <Button htmlType="submit" loading={withdrawMut.isPending}>
                {t('simulateWithdraw')}
              </Button>
            </Form>
            <Typography.Text className="panel-title" style={{ display: 'block', marginTop: 16 }}>
              {t('mfa')}
            </Typography.Text>
            {mfaQ.data?.enabled ? (
              <Space direction="vertical" style={{ width: '100%' }}>
                <Typography.Text type="secondary">
                  {t('mfaBackupRemaining')}: {mfaQ.data.backupCodesRemaining ?? 0}
                </Typography.Text>
                <Form
                  layout="inline"
                  onFinish={(v) => mfaDisableMut.mutate(String(v.totpCode))}
                >
                  <Form.Item name="totpCode" rules={[{ required: true, min: 6, max: 16 }]}>
                    <Input style={{ width: 160 }} placeholder={t('totpCode')} />
                  </Form.Item>
                  <Button danger htmlType="submit" loading={mfaDisableMut.isPending}>
                    {t('mfaDisable')}
                  </Button>
                </Form>
                <Form
                  layout="inline"
                  onFinish={(v) => mfaRegenMut.mutate(String(v.totpCode))}
                >
                  <Form.Item name="totpCode" rules={[{ required: true, len: 6 }]}>
                    <Input style={{ width: 120 }} placeholder="TOTP" maxLength={6} />
                  </Form.Item>
                  <Button htmlType="submit" loading={mfaRegenMut.isPending}>
                    {t('mfaRegenBackup')}
                  </Button>
                </Form>
                {mfaBackupCodes ? (
                  <>
                    <Typography.Text type="warning">{t('mfaBackupHint')}</Typography.Text>
                    <Typography.Paragraph copyable style={{ marginBottom: 0, fontFamily: 'monospace' }}>
                      {mfaBackupCodes.join('\n')}
                    </Typography.Paragraph>
                  </>
                ) : null}
              </Space>
            ) : (
              <Space direction="vertical" style={{ width: '100%' }}>
                <Button onClick={() => mfaSetupMut.mutate()} loading={mfaSetupMut.isPending}>
                  {t('mfaSetup')}
                </Button>
                {mfaSecret ? (
                  <>
                    <Typography.Text copyable type="secondary" style={{ wordBreak: 'break-all' }}>
                      {mfaSecret}
                    </Typography.Text>
                    <Form layout="inline" onFinish={(v) => mfaEnableMut.mutate(String(v.totpCode))}>
                      <Form.Item name="totpCode" rules={[{ required: true, len: 6 }]}>
                        <Input style={{ width: 120 }} placeholder={t('totpCode')} maxLength={6} />
                      </Form.Item>
                      <Button type="primary" htmlType="submit" loading={mfaEnableMut.isPending}>
                        {t('mfaSetup')}
                      </Button>
                    </Form>
                  </>
                ) : null}
                {mfaBackupCodes ? (
                  <>
                    <Typography.Text type="warning">{t('mfaBackupHint')}</Typography.Text>
                    <Typography.Paragraph copyable style={{ marginBottom: 0, fontFamily: 'monospace' }}>
                      {mfaBackupCodes.join('\n')}
                    </Typography.Paragraph>
                  </>
                ) : null}
              </Space>
            )}
          </section>
        </Col>

        <Col xs={24} lg={8}>
          <section className="panel">
            <Typography.Text className="panel-title">{t('recentTrades')}</Typography.Text>
            <Table
              size="small"
              pagination={false}
              rowKey={(r) => `${r.id}-${r.time}`}
              dataSource={publicQ.data ?? []}
              columns={[
                {
                  title: t('price'),
                  dataIndex: 'price',
                  render: (v, r) => (
                    <span className={r.isBuyerMaker ? 'ask' : 'bid'}>{fmtNum(v, 2)}</span>
                  ),
                },
                { title: t('qty'), dataIndex: 'qty', render: (v) => fmtNum(v, 6) },
              ]}
            />
          </section>
        </Col>
      </Row>

      <Row gutter={[12, 12]} style={{ marginTop: 12 }}>
        <Col xs={24} lg={12}>
          <section className="panel">
            <Space style={{ width: '100%', justifyContent: 'space-between', marginBottom: 8 }} wrap>
              <Typography.Text className="panel-title">{t('openOrders')}</Typography.Text>
              <Space size={4} wrap>
                <Button
                  size="small"
                  disabled={!openQ.data?.some((o) => o.side === 'BUY')}
                  loading={cancelAllMut.isPending}
                  onClick={() => cancelAllMut.mutate({ side: 'BUY' })}
                >
                  Cancel buys
                </Button>
                <Button
                  size="small"
                  disabled={!openQ.data?.some((o) => o.side === 'SELL')}
                  loading={cancelAllMut.isPending}
                  onClick={() => cancelAllMut.mutate({ side: 'SELL' })}
                >
                  Cancel sells
                </Button>
                <Button
                  size="small"
                  disabled={!openQ.data?.some((o) => o.type === 'LIMIT')}
                  loading={cancelAllMut.isPending}
                  onClick={() => cancelAllMut.mutate({ type: 'LIMIT' })}
                >
                  Cancel LIMIT
                </Button>
                <Button
                  size="small"
                  danger
                  disabled={!openQ.data?.length}
                  loading={cancelAllMut.isPending}
                  onClick={() => cancelAllMut.mutate(undefined)}
                >
                  Cancel all
                </Button>
              </Space>
            </Space>
            <Table
              size="small"
              pagination={false}
              rowKey="orderId"
              dataSource={openQ.data ?? []}
              columns={[
                { title: 'ID', dataIndex: 'orderId', width: 70 },
                {
                  title: 'List',
                  dataIndex: 'orderListId',
                  width: 70,
                  render: (v) => (v && v > 0 ? v : '—'),
                },
                { title: t('side'), dataIndex: 'side' },
                { title: t('price'), dataIndex: 'price', render: (v) => fmtNum(v, 2) },
                { title: t('qty'), dataIndex: 'origQty', render: (v) => fmtNum(v, 6) },
                { title: t('status'), dataIndex: 'status' },
                {
                  title: t('actions'),
                  render: (_, r) => (
                    <Space size={4}>
                      {(!r.orderListId || r.orderListId < 0) &&
                      (r.type === 'LIMIT' ||
                        r.type === 'STOP_LOSS_LIMIT' ||
                        r.type === 'TAKE_PROFIT_LIMIT') ? (
                        <Button
                          size="small"
                          loading={replaceMut.isPending}
                          onClick={() => {
                            const px = toNum(r.price)
                            const nextPx =
                              r.side === 'BUY'
                                ? Math.max(0.01, px - 1)
                                : px + 1
                            replaceMut.mutate({
                              cancelOrderId: r.orderId,
                              cancelReplaceMode: 'STOP_ON_FAILURE',
                              symbol: r.symbol,
                              side: r.side,
                              type: r.type,
                              tif: r.timeInForce || 'GTC',
                              price: String(nextPx),
                              ...(r.stopPrice != null && r.stopPrice !== ''
                                ? { stopPrice: String(r.stopPrice) }
                                : {}),
                              quantity: String(r.origQty),
                              clientOrderId: clientOrderId('cr'),
                            })
                          }}
                        >
                          Replace
                        </Button>
                      ) : null}
                      <Button
                        size="small"
                        danger
                        loading={cancelMut.isPending}
                        onClick={() => cancelMut.mutate(r.orderId)}
                      >
                        {t('cancel')}
                      </Button>
                    </Space>
                  ),
                },
              ]}
            />
          </section>
        </Col>
        <Col xs={24} lg={12}>
          <section className="panel">
            <Typography.Text className="panel-title">{t('myTrades')}</Typography.Text>
            <Table
              size="small"
              pagination={false}
              rowKey={(r) => `${r.tradeId}-${r.id}`}
              dataSource={myTradesQ.data ?? []}
              columns={[
                {
                  title: t('price'),
                  dataIndex: 'price',
                  render: (v, r) => <span className={r.isBuyer ? 'bid' : 'ask'}>{fmtNum(v, 2)}</span>,
                },
                { title: t('qty'), dataIndex: 'qty', render: (v) => fmtNum(v, 6) },
                { title: t('fee'), dataIndex: 'commission', render: (v) => fmtNum(v, 6) },
                {
                  title: t('role'),
                  render: (_, r) => (r.isMaker ? 'Maker' : 'Taker'),
                },
              ]}
            />
          </section>
        </Col>
      </Row>
    </div>
  )
}
