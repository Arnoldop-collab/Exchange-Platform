-- M39: per-order selfTradePreventionMode (Binance Spot); null/blank → matching engine default

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS self_trade_prevention_mode VARCHAR(32);

COMMENT ON COLUMN orders.self_trade_prevention_mode IS
    'NONE|EXPIRE_TAKER|EXPIRE_MAKER|EXPIRE_BOTH; NULL uses matching.stp-mode default';
