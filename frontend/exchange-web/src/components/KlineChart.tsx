import { useEffect, useRef } from 'react'
import { createChart, type IChartApi, type ISeriesApi, type CandlestickData, type UTCTimestamp } from 'lightweight-charts'
import type { KlineRow } from '../api/types'

type Props = {
  symbol: string
  interval: string
  rows: KlineRow[] | undefined
  height?: number
}

export function KlineChart({ symbol, interval, rows, height = 320 }: Props) {
  const wrapRef = useRef<HTMLDivElement | null>(null)
  const chartRef = useRef<IChartApi | null>(null)
  const seriesRef = useRef<ISeriesApi<'Candlestick'> | null>(null)

  useEffect(() => {
    const el = wrapRef.current
    if (!el) return

    const chart = createChart(el, {
      height,
      layout: {
        background: { color: '#12161c' },
        textColor: '#848e9c',
      },
      grid: {
        vertLines: { color: '#1e2329' },
        horzLines: { color: '#1e2329' },
      },
      rightPriceScale: { borderColor: '#1e2329' },
      timeScale: { borderColor: '#1e2329', timeVisible: true, secondsVisible: false },
      crosshair: { mode: 0 },
    })
    const series = chart.addCandlestickSeries({
      upColor: '#0ecb81',
      downColor: '#f6465d',
      borderUpColor: '#0ecb81',
      borderDownColor: '#f6465d',
      wickUpColor: '#0ecb81',
      wickDownColor: '#f6465d',
    })
    chartRef.current = chart
    seriesRef.current = series

    const ro = new ResizeObserver(() => {
      if (wrapRef.current) {
        chart.applyOptions({ width: wrapRef.current.clientWidth })
      }
    })
    ro.observe(el)
    chart.applyOptions({ width: el.clientWidth })

    return () => {
      ro.disconnect()
      chart.remove()
      chartRef.current = null
      seriesRef.current = null
    }
  }, [height])

  useEffect(() => {
    const series = seriesRef.current
    const chart = chartRef.current
    if (!series || !chart) return
    const data: CandlestickData[] = (rows ?? []).map((r) => ({
      time: Math.floor(Number(r[0]) / 1000) as UTCTimestamp,
      open: Number(r[1]),
      high: Number(r[2]),
      low: Number(r[3]),
      close: Number(r[4]),
    }))
    series.setData(data)
    chart.timeScale().fitContent()
  }, [rows, symbol])

  return (
    <div className="kline-wrap">
      <div className="kline-meta">
        <span>{symbol}</span>
        <span className="muted">{interval} · LOCAL</span>
      </div>
      <div ref={wrapRef} className="kline-chart" />
      {!rows?.length ? <div className="kline-empty">暂无 K 线（成交后由撮合清算投影生成）</div> : null}
    </div>
  )
}
