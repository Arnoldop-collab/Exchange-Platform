-- M61: Binance Spot iceberg orders (icebergQty)

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS iceberg_qty NUMERIC(36, 18);

COMMENT ON COLUMN orders.iceberg_qty IS 'Visible slice size; NULL = non-iceberg';
