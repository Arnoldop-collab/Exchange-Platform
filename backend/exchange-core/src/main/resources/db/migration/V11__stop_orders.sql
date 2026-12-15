-- M18: Binance Spot–style conditional stop-limit orders

ALTER TABLE orders
    ALTER COLUMN ord_type TYPE VARCHAR(32);

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS stop_price NUMERIC(36, 18),
    ADD COLUMN IF NOT EXISTS triggered BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_orders_stop_pending
    ON orders(symbol, status)
    WHERE status = 'PENDING_TRIGGER' AND triggered = FALSE;
