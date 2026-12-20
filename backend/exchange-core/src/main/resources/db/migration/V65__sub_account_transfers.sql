-- M130: LOCAL sub-account Spot universal transfer + history
-- Futures/margin account types remain unsupported.

CREATE TABLE IF NOT EXISTS sub_account_transfers (
    id                  BIGSERIAL PRIMARY KEY,
    master_user_id      UUID NOT NULL REFERENCES users(id),
    from_email          VARCHAR(320) NOT NULL,
    to_email            VARCHAR(320) NOT NULL,
    asset_code          VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount              NUMERIC(36, 18) NOT NULL,
    from_account_type   VARCHAR(32) NOT NULL DEFAULT 'SPOT',
    to_account_type     VARCHAR(32) NOT NULL DEFAULT 'SPOT',
    status              VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
    client_tran_id      VARCHAR(128) NOT NULL,
    ledger_tx_id        UUID NOT NULL,
    create_time_ms      BIGINT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_sub_xfer_client UNIQUE (master_user_id, client_tran_id),
    CONSTRAINT chk_sub_xfer_amount CHECK (amount > 0),
    CONSTRAINT chk_sub_xfer_emails CHECK (from_email <> to_email),
    CONSTRAINT chk_sub_xfer_acct_type CHECK (
        from_account_type = 'SPOT' AND to_account_type = 'SPOT'),
    CONSTRAINT chk_sub_xfer_status CHECK (status = 'SUCCESS')
);

CREATE INDEX IF NOT EXISTS idx_sub_xfer_master_time
    ON sub_account_transfers (master_user_id, create_time_ms DESC);

CREATE INDEX IF NOT EXISTS idx_sub_xfer_from
    ON sub_account_transfers (master_user_id, from_email, create_time_ms DESC);

CREATE INDEX IF NOT EXISTS idx_sub_xfer_to
    ON sub_account_transfers (master_user_id, to_email, create_time_ms DESC);

COMMENT ON TABLE sub_account_transfers IS
    'LOCAL master/sub Spot universal transfers; futures/margin deferred';
