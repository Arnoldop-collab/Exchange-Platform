-- M65: Binance Spot myPreventedMatches (STP audit trail)

CREATE TABLE IF NOT EXISTS prevented_matches (
    id              BIGSERIAL PRIMARY KEY,
    symbol          VARCHAR(32) NOT NULL,
    account_id      UUID NOT NULL,
    taker_order_id  BIGINT NOT NULL,
    maker_order_id  BIGINT NOT NULL,
    price           NUMERIC(36, 18) NOT NULL,
    taker_prevented_qty NUMERIC(36, 18) NOT NULL,
    maker_prevented_qty NUMERIC(36, 18) NOT NULL,
    self_trade_prevention_mode VARCHAR(32) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_prevented_matches_account_id
    ON prevented_matches (account_id, id DESC);

CREATE INDEX IF NOT EXISTS idx_prevented_matches_symbol_account
    ON prevented_matches (account_id, symbol, id DESC);

COMMENT ON TABLE prevented_matches IS 'STP prevented match audit (Binance myPreventedMatches)';
