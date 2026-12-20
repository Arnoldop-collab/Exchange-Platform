-- M127: LOCAL custody delegation history (Binance /sapi/v1/asset/custody/transfer-history)
-- Preference/audit for master→delegation; LOCAL ops seed moves funds via ledger sim.
-- Real custody / mainnet signing remains disabled.

CREATE TABLE IF NOT EXISTS asset_custody_transfers (
    id                 BIGSERIAL PRIMARY KEY,
    master_user_id     UUID NOT NULL REFERENCES users(id),
    account_id         UUID NOT NULL REFERENCES accounts(id),
    email              VARCHAR(255) NOT NULL,
    transfer_type      VARCHAR(16) NOT NULL,
    asset_code         VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount             NUMERIC(36, 18) NOT NULL,
    client_tran_id     VARCHAR(128) NOT NULL,
    ledger_tx_id       UUID NOT NULL,
    create_time_ms     BIGINT NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_custody_client_tran UNIQUE (master_user_id, client_tran_id),
    CONSTRAINT chk_custody_amount CHECK (amount > 0),
    CONSTRAINT chk_custody_type CHECK (transfer_type IN ('Delegate', 'Undelegate'))
);

CREATE INDEX IF NOT EXISTS idx_custody_master_email_time
    ON asset_custody_transfers (master_user_id, email, create_time_ms DESC);

COMMENT ON TABLE asset_custody_transfers IS
    'LOCAL master custody Delegate/Undelegate history; no real custody custody domain';
