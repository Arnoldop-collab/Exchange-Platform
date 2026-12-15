import { useEffect, useRef } from 'react'
import { useQueryClient } from '@tanstack/react-query'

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

    ws.onopen = () => {
      const s = symbolRef.current.toLowerCase()
      ws.send(
        JSON.stringify({
          method: 'SUBSCRIBE',
          params: [`${s}@trade`, `${s}@ticker`, `${s}@depth`],
          id: 1,
        }),
      )
    }

    ws.onmessage = (ev) => {
      try {
        const msg = JSON.parse(String(ev.data)) as { stream?: string; data?: unknown }
        const stream = msg.stream ?? ''
        const sym = symbolRef.current
        if (stream.startsWith('trade@')) {
          void qc.invalidateQueries({ queryKey: ['publicTrades', sym] })
          void qc.invalidateQueries({ queryKey: ['klines', sym] })
        }
        if (stream.startsWith('depth@')) {
          if (msg.data) {
            qc.setQueryData(['depth', sym], msg.data)
          } else {
            void qc.invalidateQueries({ queryKey: ['depth', sym] })
          }
        }
        if (stream.startsWith('ticker@')) {
          void qc.invalidateQueries({ queryKey: ['ticker', sym] })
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
            params: [`${s}@trade`, `${s}@ticker`, `${s}@depth`],
            id: 2,
          }),
        )
      }
      ws.close()
      void alive
    }
  }, [enabled, symbol, qc])
}
