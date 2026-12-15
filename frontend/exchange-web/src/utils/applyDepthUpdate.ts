import type { Depth } from '../api/types'

type Level = [string | number, string | number]

function toMap(levels: Level[] | undefined): Map<string, string> {
  const m = new Map<string, string>()
  for (const row of levels ?? []) {
    if (!row || row.length < 2) continue
    const px = String(row[0])
    const qty = String(row[1])
    if (Number(qty) > 0) m.set(px, qty)
  }
  return m
}

function applySide(map: Map<string, string>, deltas: Level[] | undefined) {
  for (const row of deltas ?? []) {
    if (!row || row.length < 2) continue
    const px = String(row[0])
    const qty = String(row[1])
    if (Number(qty) === 0) map.delete(px)
    else map.set(px, qty)
  }
}

function sortedBids(map: Map<string, string>): Level[] {
  return [...map.entries()]
    .sort((a, b) => Number(b[0]) - Number(a[0]))
    .map(([p, q]) => [p, q])
}

function sortedAsks(map: Map<string, string>): Level[] {
  return [...map.entries()]
    .sort((a, b) => Number(a[0]) - Number(b[0]))
    .map(([p, q]) => [p, q])
}

/** Binance Spot–style depthUpdate apply; returns null if sequence gap → caller should resync REST. */
export function applyDepthUpdate(
  book: Depth | undefined,
  update: {
    U?: number
    u?: number
    b?: Level[]
    a?: Level[]
    s?: string
  },
): Depth | null {
  if (!book || update.u == null) return null
  const last = Number(book.lastUpdateId ?? 0)
  const U = Number(update.U ?? update.u)
  const u = Number(update.u)
  // Gap: first new event must overlap or continue from last+1
  if (last > 0 && u <= last) {
    return book // stale
  }
  if (last > 0 && U > last + 1) {
    return null // resync
  }
  const bids = toMap(book.bids as Level[])
  const asks = toMap(book.asks as Level[])
  applySide(bids, update.b)
  applySide(asks, update.a)
  return {
    ...book,
    lastUpdateId: u,
    bids: sortedBids(bids),
    asks: sortedAsks(asks),
  }
}
