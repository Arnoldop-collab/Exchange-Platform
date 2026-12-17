-- M71: Binance Spot SOR flags on orders (LOCAL single-book: used_sor + working_floor=EXCHANGE)

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS used_sor BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS working_floor VARCHAR(16);

COMMENT ON COLUMN orders.used_sor IS 'True when order was placed via POST /sor/order';
COMMENT ON COLUMN orders.working_floor IS 'SOR or EXCHANGE; set when used_sor; LOCAL single-book uses EXCHANGE';
