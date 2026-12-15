import { useMemo } from 'react'
import { cumulativeAsks, cumulativeBids, maxCum, toNum } from '../utils/depthMath'

type Props = {
  symbol: string
  bids: Array<[string | number, string | number]> | undefined
  asks: Array<[string | number, string | number]> | undefined
  height?: number
}

/**
 * Binance Spot–style depth area chart: bids (green) left of mid, asks (red) right.
 * X = price, Y = cumulative size.
 */
export function DepthChart({ symbol, bids, asks, height = 220 }: Props) {
  const model = useMemo(() => {
    const bidPts = cumulativeBids(bids ?? [])
    const askPts = cumulativeAsks(asks ?? [])
    const maxY = maxCum(bidPts, askPts)
    const prices = [...bidPts.map((p) => p.price), ...askPts.map((p) => p.price)]
    if (prices.length === 0) {
      return null
    }
    const minP = Math.min(...prices)
    const maxP = Math.max(...prices)
    const span = Math.max(maxP - minP, 1e-8)
    const mid =
      bidPts.length && askPts.length
        ? (bidPts[0].price + askPts[0].price) / 2
        : bidPts.length
          ? bidPts[0].price
          : askPts[0].price

    const w = 640
    const h = height
    const padL = 8
    const padR = 8
    const padT = 8
    const padB = 20
    const plotW = w - padL - padR
    const plotH = h - padT - padB

    const xOf = (price: number) => padL + ((price - minP) / span) * plotW
    const yOf = (cum: number) => padT + plotH - (cum / maxY) * plotH

    const bidPath = buildAreaPath(bidPts, xOf, yOf, padT + plotH, true)
    const askPath = buildAreaPath(askPts, xOf, yOf, padT + plotH, false)

    return {
      w,
      h,
      bidPath,
      askPath,
      midX: xOf(mid),
      midLabel: mid,
      minP,
      maxP,
      maxY,
      empty: false,
    }
  }, [bids, asks, height])

  if (!model) {
    return (
      <div className="depth-chart-wrap" style={{ height }}>
        <div className="depth-meta">
          <span>{symbol} Depth</span>
          <span className="muted">LOCAL</span>
        </div>
        <div className="depth-empty">No book</div>
      </div>
    )
  }

  return (
    <div className="depth-chart-wrap">
      <div className="depth-meta">
        <span>{symbol} Depth</span>
        <span className="muted">
          mid {formatPx(model.midLabel)} · maxCum {formatQty(model.maxY)}
        </span>
      </div>
      <svg
        className="depth-svg"
        viewBox={`0 0 ${model.w} ${model.h}`}
        preserveAspectRatio="none"
        role="img"
        aria-label={`${symbol} depth chart`}
      >
        <line
          x1={model.midX}
          y1={8}
          x2={model.midX}
          y2={model.h - 20}
          stroke="#2b3139"
          strokeDasharray="4 4"
        />
        <path d={model.bidPath} fill="rgba(14, 203, 129, 0.28)" stroke="#0ecb81" strokeWidth="1.5" />
        <path d={model.askPath} fill="rgba(246, 70, 93, 0.28)" stroke="#f6465d" strokeWidth="1.5" />
        <text x={8} y={model.h - 6} fill="#848e9c" fontSize="11">
          {formatPx(model.minP)}
        </text>
        <text x={model.w - 8} y={model.h - 6} fill="#848e9c" fontSize="11" textAnchor="end">
          {formatPx(model.maxP)}
        </text>
      </svg>
    </div>
  )
}

function buildAreaPath(
  pts: { price: number; cum: number }[],
  xOf: (p: number) => number,
  yOf: (c: number) => number,
  baselineY: number,
  bids: boolean,
): string {
  if (pts.length === 0) return ''
  // For bids, draw from mid (best) toward lower prices — already ordered best-first.
  // Close polygon to baseline.
  const first = pts[0]
  const last = pts[pts.length - 1]
  let d = `M ${xOf(first.price)} ${baselineY}`
  d += ` L ${xOf(first.price)} ${yOf(first.cum)}`
  for (let i = 1; i < pts.length; i++) {
    d += ` L ${xOf(pts[i].price)} ${yOf(pts[i].cum)}`
  }
  d += ` L ${xOf(last.price)} ${baselineY} Z`
  void bids
  return d
}

function formatPx(n: number) {
  return toNum(n).toLocaleString(undefined, { maximumFractionDigits: 2 })
}

function formatQty(n: number) {
  return toNum(n).toLocaleString(undefined, { maximumFractionDigits: 4 })
}
