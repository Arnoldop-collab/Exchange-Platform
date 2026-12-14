-- M5: enrich trades for clearing audit (fees) and query indexes
ALTER TABLE trades
    ADD COLUMN IF NOT EXISTS maker_fee NUMERIC(36, 18) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS taker_fee NUMERIC(36, 18) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS fee_asset VARCHAR(16) NOT NULL DEFAULT 'USDT';

CREATE INDEX IF NOT EXISTS idx_trades_maker_account_created
    ON trades (maker_account_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_trades_taker_account_created
    ON trades (taker_account_id, created_at DESC);
