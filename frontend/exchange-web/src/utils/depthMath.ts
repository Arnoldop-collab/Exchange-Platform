/** Binance-style cumulative depth points from [price, qty] levels. */

export type DepthLevel = [number, number]

export type CumPoint = { price: number; qty: number; cum: number }

export function toNum(v: string | number | undefined | null): number {
  if (v == null) return 0
  const n = typeof v === 'number' ? v : Number(v)
  return Number.isFinite(n) ? n : 0
}

/** Bids: best (highest) first → accumulate toward lower prices. */
export function cumulativeBids(levels: Array<[string | number, string | number]>): CumPoint[] {
  let cum = 0
  const out: CumPoint[] = []
  for (const [p, q] of levels) {
    const price = toNum(p)
    const qty = toNum(q)
    if (price <= 0 || qty <= 0) continue
    cum += qty
    out.push({ price, qty, cum })
  }
  return out
}

/** Asks: best (lowest) first → accumulate toward higher prices. */
export function cumulativeAsks(levels: Array<[string | number, string | number]>): CumPoint[] {
  let cum = 0
  const out: CumPoint[] = []
  for (const [p, q] of levels) {
    const price = toNum(p)
    const qty = toNum(q)
    if (price <= 0 || qty <= 0) continue
    cum += qty
    out.push({ price, qty, cum })
  }
  return out
}

export function maxCum(bids: CumPoint[], asks: CumPoint[]): number {
  const b = bids.length ? bids[bids.length - 1].cum : 0
  const a = asks.length ? asks[asks.length - 1].cum : 0
  return Math.max(b, a, 1e-12)
}
