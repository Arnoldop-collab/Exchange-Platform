-- M58: Binance Spot trailing stop (trailingDelta in BIPs)

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS trailing_delta BIGINT,
    ADD COLUMN IF NOT EXISTS trail_extreme NUMERIC(36, 18),
    ADD COLUMN IF NOT EXISTS trailing_armed BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN orders.trailing_delta IS 'Callback rate in BIPs (1 BIP = 0.01%); NULL = classic stopPrice-only';
COMMENT ON COLUMN orders.trail_extreme IS 'Tracked high (SELL) or low (BUY) after trailing armed';
COMMENT ON COLUMN orders.trailing_armed IS 'TRUE once stopPrice arm condition met, or immediately when stopPrice omitted';
