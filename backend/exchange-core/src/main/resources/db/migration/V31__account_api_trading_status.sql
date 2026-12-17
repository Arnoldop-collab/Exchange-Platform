-- M72: Binance Spot–style account API trading lock (LOCAL risk control)

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS api_trading_locked BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS api_trading_recover_at TIMESTAMPTZ;

COMMENT ON COLUMN accounts.api_trading_locked IS 'When true, place/SOR trading APIs reject with API_TRADE_LOCKED';
COMMENT ON COLUMN accounts.api_trading_recover_at IS 'Planned unlock instant (epoch millis in API); NULL if unlocked';
