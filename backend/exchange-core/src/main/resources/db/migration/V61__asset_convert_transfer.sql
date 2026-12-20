-- M125: LOCAL asset convert-transfer (Binance /sapi/v1/asset/convert-transfer)
-- Stablecoin 1:1 pairs only (USDT↔USDC). No mainnet custody.

INSERT INTO assets (code, name, precision_scale, status) VALUES
    ('USDC', 'USD Coin', 8, 'ENABLED')
ON CONFLICT (code) DO NOTHING;

INSERT INTO ledger_accounts (id, account_code, owner_account_id, account_class, asset_code, mode)
VALUES
    ('00000000-0000-0000-0000-000000000005', 'SYS:HOT_WALLET_SIM:USDC:LOCAL', NULL, 'HOT_WALLET_SIM', 'USDC', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000014', 'SYS:FEE_REVENUE:USDC:LOCAL', NULL, 'FEE_REVENUE', 'USDC', 'LOCAL')
ON CONFLICT (account_code) DO NOTHING;

INSERT INTO dust_asset_rates (asset_code, to_bnb_rate, to_btc_rate, max_dust_amount) VALUES
    ('USDC', 0.001500000000000000, 0.000010000000000000, 20)
ON CONFLICT (asset_code) DO NOTHING;

CREATE TABLE IF NOT EXISTS asset_convert_transfers (
    id                 BIGSERIAL PRIMARY KEY,
    user_id            UUID NOT NULL REFERENCES users(id),
    account_id         UUID NOT NULL REFERENCES accounts(id),
    account_type       VARCHAR(16) NOT NULL,
    deducted_asset     VARCHAR(16) NOT NULL REFERENCES assets(code),
    deducted_amount    NUMERIC(36, 18) NOT NULL,
    target_asset       VARCHAR(16) NOT NULL REFERENCES assets(code),
    target_amount      NUMERIC(36, 18) NOT NULL,
    transfer_type      INTEGER NOT NULL DEFAULT 244,
    status             CHAR(1) NOT NULL DEFAULT 'S',
    client_tran_id     VARCHAR(128) NOT NULL,
    ledger_tx_id       UUID NOT NULL,
    create_time_ms     BIGINT NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_convert_transfer_client UNIQUE (user_id, client_tran_id),
    CONSTRAINT chk_convert_transfer_amounts CHECK (deducted_amount > 0 AND target_amount > 0),
    CONSTRAINT chk_convert_transfer_assets CHECK (deducted_asset <> target_asset),
    CONSTRAINT chk_convert_transfer_account_type CHECK (account_type IN ('MAIN', 'CARD')),
    CONSTRAINT chk_convert_transfer_type CHECK (transfer_type = 244),
    CONSTRAINT chk_convert_transfer_status CHECK (status = 'S')
);

CREATE INDEX IF NOT EXISTS idx_convert_transfer_user_time
    ON asset_convert_transfers (user_id, create_time_ms DESC);

CREATE INDEX IF NOT EXISTS idx_convert_transfer_account_time
    ON asset_convert_transfers (account_id, create_time_ms DESC);

COMMENT ON TABLE asset_convert_transfers IS
    'LOCAL stablecoin convert-transfer (Binance type 244); 1:1 USDT/USDC; SUCCESS only';
