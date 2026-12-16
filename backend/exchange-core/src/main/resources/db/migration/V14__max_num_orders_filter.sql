-- M27: Binance Spot–style MAX_NUM_ORDERS / MAX_NUM_ALGO_ORDERS

ALTER TABLE symbols
    ADD COLUMN IF NOT EXISTS max_num_orders INT NOT NULL DEFAULT 200,
    ADD COLUMN IF NOT EXISTS max_num_algo_orders INT NOT NULL DEFAULT 5;

COMMENT ON COLUMN symbols.max_num_orders IS 'MAX_NUM_ORDERS: max open orders per account+symbol (NEW/PARTIALLY_FILLED/PENDING_TRIGGER)';
COMMENT ON COLUMN symbols.max_num_algo_orders IS 'MAX_NUM_ALGO_ORDERS: max open algo (stop) orders per account+symbol';

-- ETHUSDT: tighter algo cap for LOCAL smoke without flooding BTCUSDT
UPDATE symbols SET max_num_orders = 200, max_num_algo_orders = 5 WHERE symbol IN ('BTCUSDT', 'ETHUSDT');
