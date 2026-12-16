-- M63: Binance Spot GTD (goodTillDate)

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS good_till_date TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_orders_gtd_due
    ON orders (good_till_date)
    WHERE tif = 'GTD'
      AND good_till_date IS NOT NULL
      AND status IN ('NEW', 'PARTIALLY_FILLED');

COMMENT ON COLUMN orders.good_till_date IS 'GTD expiry instant; NULL when timeInForce is not GTD';
