import { useEffect, useRef } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { exchangeApi } from '../api/exchange'

/** Binance-style private user stream via listenKey → /ws/v1/userData. */
export function useUserDataWs(enabled: boolean) {
  const qc = useQueryClient()
  const listenKeyRef = useRef<string | null>(null)

  useEffect(() => {
    if (!enabled) return
    let alive = true
    let ws: WebSocket | null = null
    let pingTimer = 0
    let keepTimer = 0

    const connect = async () => {
      try {
        const created = await exchangeApi.createUserDataStream()
        if (!alive) {
          await exchangeApi.closeUserDataStream(created.listenKey).catch(() => undefined)
          return
        }
        listenKeyRef.current = created.listenKey
        const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
        ws = new WebSocket(`${proto}://${window.location.host}/ws/v1/userData?listenKey=${created.listenKey}`)

        ws.onmessage = (ev) => {
          try {
            const msg = JSON.parse(String(ev.data)) as { e?: string }
            if (msg.e === 'executionReport') {
              void qc.invalidateQueries({ queryKey: ['openOrders'] })
              void qc.invalidateQueries({ queryKey: ['myTrades'] })
            }
            if (msg.e === 'outboundAccountPosition' || msg.e === 'executionReport') {
              void qc.invalidateQueries({ queryKey: ['balances'] })
            }
          } catch {
            /* ping/pong text */
          }
        }

        pingTimer = window.setInterval(() => {
          if (ws && ws.readyState === WebSocket.OPEN) ws.send('ping')
        }, 15000)

        keepTimer = window.setInterval(() => {
          const key = listenKeyRef.current
          if (key) void exchangeApi.keepaliveUserDataStream(key).catch(() => undefined)
        }, 30 * 60 * 1000)
      } catch {
        /* REST poll remains the fallback */
      }
    }

    void connect()

    return () => {
      alive = false
      window.clearInterval(pingTimer)
      window.clearInterval(keepTimer)
      const key = listenKeyRef.current
      listenKeyRef.current = null
      if (ws && ws.readyState === WebSocket.OPEN) ws.close()
      if (key) void exchangeApi.closeUserDataStream(key).catch(() => undefined)
    }
  }, [enabled, qc])
}
