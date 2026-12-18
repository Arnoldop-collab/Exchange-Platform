-- M96: LOCAL Cloud-Mining payment/refund ledger (Binance asset/ledger-transfer/cloud-mining/queryByPage)

CREATE TABLE IF NOT EXISTS asset_cloud_mining_transfers (
    id                 BIGSERIAL PRIMARY KEY,
    account_id         UUID NOT NULL REFERENCES accounts(id),
    user_id            UUID NOT NULL REFERENCES users(id),
    asset_code         VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount             NUMERIC(36, 18) NOT NULL,
    transfer_type      INTEGER NOT NULL,
    status             CHAR(1) NOT NULL DEFAULT 'S',
    client_tran_id     VARCHAR(128) NOT NULL,
    ledger_tx_id       UUID NOT NULL,
    create_time_ms     BIGINT NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_cloud_mining_client_tran UNIQUE (account_id, client_tran_id),
    CONSTRAINT chk_cloud_mining_amount CHECK (amount > 0),
    CONSTRAINT chk_cloud_mining_type CHECK (transfer_type IN (248, 249)),
    CONSTRAINT chk_cloud_mining_status CHECK (status = 'S')
);

CREATE INDEX IF NOT EXISTS idx_cloud_mining_account_time
    ON asset_cloud_mining_transfers (account_id, create_time_ms DESC);

COMMENT ON TABLE asset_cloud_mining_transfers IS
    'LOCAL Cloud-Mining payment(248)/refund(249); SUCCESS only; no real mining custody';
COMMENT ON COLUMN asset_cloud_mining_transfers.transfer_type IS
    'Binance type: 248=payment, 249=refund';
