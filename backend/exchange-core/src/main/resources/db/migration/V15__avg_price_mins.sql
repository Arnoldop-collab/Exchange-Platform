-- M38: Binance Spot PERCENT_PRICE.avgPriceMins — VWAP lookback for percent band reference

ALTER TABLE symbols
    ADD COLUMN IF NOT EXISTS avg_price_mins INT NOT NULL DEFAULT 0;

COMMENT ON COLUMN symbols.avg_price_mins IS
    'PERCENT_PRICE avgPriceMins: when >0 use volume-weighted avg over N minutes as ref; 0 = book/last';

-- LOCAL default: enable 5-minute VWAP reference for BTCUSDT (Binance Spot common default).
UPDATE symbols SET avg_price_mins = 5 WHERE symbol = 'BTCUSDT' AND avg_price_mins = 0;
