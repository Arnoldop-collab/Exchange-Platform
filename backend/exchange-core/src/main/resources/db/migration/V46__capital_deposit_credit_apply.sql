-- M94: LOCAL one-click arrival deposit apply (expired / wrong / waiting-confirm deposits)

CREATE TABLE IF NOT EXISTS capital_deposit_arrivals (
    id                 BIGSERIAL PRIMARY KEY,
    account_id         UUID NOT NULL REFERENCES accounts(id),
    user_id            UUID NOT NULL REFERENCES users(id),
    coin               VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount             NUMERIC(36, 18) NOT NULL,
    network            VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    address            VARCHAR(256) NOT NULL DEFAULT '',
    address_tag        VARCHAR(128) NOT NULL DEFAULT '',
    tx_id              VARCHAR(128) NOT NULL,
    status             SMALLINT NOT NULL,
    ledger_tx_id       UUID,
    insert_time_ms     BIGINT NOT NULL,
    complete_time_ms   BIGINT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_capital_deposit_arrivals_tx UNIQUE (tx_id),
    CONSTRAINT chk_capital_deposit_arrivals_amount CHECK (amount > 0),
    CONSTRAINT chk_capital_deposit_arrivals_status CHECK (status IN (1, 7, 8))
);

CREATE INDEX IF NOT EXISTS idx_capital_deposit_arrivals_account_time
    ON capital_deposit_arrivals (account_id, insert_time_ms DESC);

COMMENT ON TABLE capital_deposit_arrivals IS
    'LOCAL deposits awaiting one-click credit (status 7 Wrong / 8 Waiting confirm → 1 Success); no mainnet custody';
COMMENT ON COLUMN capital_deposit_arrivals.status IS
    'Binance deposit status: 1=Success, 7=Wrong Deposit, 8=Waiting User confirm';
