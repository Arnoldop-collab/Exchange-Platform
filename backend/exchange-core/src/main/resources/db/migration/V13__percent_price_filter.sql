-- M24: Binance Spot–style PERCENT_PRICE filter bounds on symbols

ALTER TABLE symbols
    ADD COLUMN IF NOT EXISTS percent_multiplier_up NUMERIC(20, 8) NOT NULL DEFAULT 5,
    ADD COLUMN IF NOT EXISTS percent_multiplier_down NUMERIC(20, 8) NOT NULL DEFAULT 0.2;

COMMENT ON COLUMN symbols.percent_multiplier_up IS 'PERCENT_PRICE multiplierUp (price <= ref * up)';
COMMENT ON COLUMN symbols.percent_multiplier_down IS 'PERCENT_PRICE multiplierDown (price >= ref * down)';
