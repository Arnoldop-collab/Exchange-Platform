-- M126: LOCAL auto-converting stable coin preferences
-- Binance GET/POST /sapi/v1/capital/contract/convertible-coins
-- Preference only — does not move funds or enable mainnet custody.

CREATE TABLE IF NOT EXISTS account_convertible_coins (
    user_id     UUID NOT NULL REFERENCES users(id),
    coin        VARCHAR(16) NOT NULL,
    enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, coin),
    CONSTRAINT chk_convertible_coin CHECK (coin IN ('USDC', 'TUSD', 'USDP'))
);

CREATE INDEX IF NOT EXISTS idx_convertible_coins_user
    ON account_convertible_coins (user_id);

COMMENT ON TABLE account_convertible_coins IS
    'LOCAL deposit/withdraw stable auto-convert prefs (USDC/TUSD/USDP); rates projected 1:1';
