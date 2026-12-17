-- M68: cumulative STP prevented quantity (Binance Spot preventedQuantity)

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS prevented_qty NUMERIC(36, 18) NOT NULL DEFAULT 0;

COMMENT ON COLUMN orders.prevented_qty IS 'Cumulative qty expired/blocked by STP (esp. DECREMENT)';
