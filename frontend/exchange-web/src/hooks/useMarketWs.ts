import { useEffect, useRef } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import type { BookTicker, Depth } from '../api/types'
import { applyDepthUpdate } from '../utils/applyDepthUpdate'

/** Subscribe to Binance-style streams via /ws/v1/market and invalidate React Query caches. */
export function useMarketWs(symbol: string, enabled: boolean) {
  const qc = useQueryClient()
  const symbolRef = useRef(symbol)
  symbolRef.current = symbol

  useEffect(() => {
    if (!enabled) return
    const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
    const url = `${proto}://${window.location.host}/ws/v1/market`
    const ws = new WebSocket(url)
    let alive = true

    const streams = (s: string) => [
      `${s}@trade`,
      `${s}@aggTrade`,
      `${s}@ticker`,
      `${s}@bookTicker`,
      `${s}@depth`,
      `${s}@depthUpdate`,
    ]

    ws.onopen = () => {
      const s = symbolRef.current.toLowerCase()
      ws.send(
        JSON.stringify({
          method: 'SUBSCRIBE',
          params: streams(s),
          id: 1,
        }),
      )
    }

    ws.onmessage = (ev) => {
      try {
        const msg = JSON.parse(String(ev.data)) as { stream?: string; data?: unknown }
        const stream = (msg.stream ?? '').toLowerCase()
        const sym = symbolRef.current
        if (stream.startsWith('trade@') || stream.startsWith('aggtrade@')) {
          void qc.invalidateQueries({ queryKey: ['publicTrades', sym] })
          void qc.invalidateQueries({ queryKey: ['klines', sym] })
          void qc.invalidateQueries({ queryKey: ['aggTrades', sym] })
        }
        if (stream.startsWith('depthupdate@')) {
          const data = msg.data as {
            e?: string
            U?: number
            u?: number
            b?: Array<[string | number, string | number]>
            a?: Array<[string | number, string | number]>
          }
          const prev = qc.getQueryData<Depth>(['depth', sym])
          const next = applyDepthUpdate(prev, data ?? {})
          if (next) {
            qc.setQueryData(['depth', sym], next)
          } else {
            void qc.invalidateQueries({ queryKey: ['depth', sym] })
          }
        } else if (stream.startsWith('depth@')) {
          // Full snapshot (compat / resync)
          if (msg.data) {
            qc.setQueryData(['depth', sym], msg.data)
          } else {
            void qc.invalidateQueries({ queryKey: ['depth', sym] })
          }
        }
        if (stream.startsWith('ticker@')) {
          void qc.invalidateQueries({ queryKey: ['ticker', sym] })
        }
        if (stream.startsWith('bookticker@')) {
          const d = msg.data as {
            s?: string
            b?: string
            B?: string
            a?: string
            A?: string
            u?: number
          }
          if (d) {
            const next: BookTicker = {
              symbol: d.s ?? sym,
              bidPrice: d.b,
              bidQty: d.B,
              askPrice: d.a,
              askQty: d.A,
              lastUpdateId: d.u,
              source: 'LOCAL',
            }
            qc.setQueryData(['bookTicker', sym], next)
          } else {
            void qc.invalidateQueries({ queryKey: ['bookTicker', sym] })
          }
        }
      } catch {
        /* ignore non-json ping */
      }
    }

    const ping = window.setInterval(() => {
      if (ws.readyState === WebSocket.OPEN) ws.send('ping')
    }, 15000)

    return () => {
      alive = false
      window.clearInterval(ping)
      if (ws.readyState === WebSocket.OPEN) {
        const s = symbolRef.current.toLowerCase()
        ws.send(
          JSON.stringify({
            method: 'UNSUBSCRIBE',
            params: streams(s),
            id: 2,
          }),
        )
      }
      ws.close()
      void alive
    }
  }, [enabled, symbol, qc])
}
