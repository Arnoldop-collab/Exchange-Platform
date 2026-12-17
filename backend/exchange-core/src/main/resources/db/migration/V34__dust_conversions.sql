-- M76: LOCAL dust → BNB conversion (Binance Spot asset/dust | dust-btc | dribblet)
-- Rates are simulated LOCAL quotes, not live market prices. Mainnet custody remains disabled.

INSERT INTO assets (code, name, precision_scale, status) VALUES
    ('BNB', 'BNB', 8, 'ENABLED')
ON CONFLICT (code) DO NOTHING;

INSERT INTO ledger_accounts (id, account_code, owner_account_id, account_class, asset_code, mode)
VALUES
    ('00000000-0000-0000-0000-000000000004', 'SYS:HOT_WALLET_SIM:BNB:LOCAL', NULL, 'HOT_WALLET_SIM', 'BNB', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000013', 'SYS:FEE_REVENUE:BNB:LOCAL', NULL, 'FEE_REVENUE', 'BNB', 'LOCAL')
ON CONFLICT (account_code) DO NOTHING;

-- Simulated LOCAL exchange rates for dust preview/convert (1 unit asset → BNB/BTC).
CREATE TABLE IF NOT EXISTS dust_asset_rates (
    asset_code       VARCHAR(16) PRIMARY KEY REFERENCES assets(code),
    to_bnb_rate      NUMERIC(36, 18) NOT NULL,
    to_btc_rate      NUMERIC(36, 18) NOT NULL,
    max_dust_amount  NUMERIC(36, 18) NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_dust_rates_positive CHECK (to_bnb_rate > 0 AND to_btc_rate > 0 AND max_dust_amount > 0)
);

INSERT INTO dust_asset_rates (asset_code, to_bnb_rate, to_btc_rate, max_dust_amount) VALUES
    ('USDT', 0.001500000000000000, 0.000010000000000000, 20),
    ('BTC',  15.000000000000000000, 1.000000000000000000, 0.001),
    ('ETH',  0.500000000000000000, 0.033000000000000000, 0.02)
ON CONFLICT (asset_code) DO NOTHING;

CREATE TABLE IF NOT EXISTS dust_conversions (
    id                          BIGSERIAL PRIMARY KEY,
    account_id                  UUID NOT NULL REFERENCES accounts(id),
    operate_time_ms             BIGINT NOT NULL,
    total_transfered_amount     NUMERIC(36, 18) NOT NULL,
    total_service_charge_amount NUMERIC(36, 18) NOT NULL,
    ledger_tx_id                UUID,
    idempotency_key             VARCHAR(128) NOT NULL,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_dust_conversions_idempotency UNIQUE (idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_dust_conversions_account_time
    ON dust_conversions (account_id, operate_time_ms DESC);

CREATE TABLE IF NOT EXISTS dust_conversion_details (
    id                     BIGSERIAL PRIMARY KEY,
    conversion_id          BIGINT NOT NULL REFERENCES dust_conversions(id) ON DELETE CASCADE,
    from_asset             VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount                 NUMERIC(36, 18) NOT NULL,
    transfered_amount      NUMERIC(36, 18) NOT NULL,
    service_charge_amount  NUMERIC(36, 18) NOT NULL,
    operate_time_ms        BIGINT NOT NULL,
    CONSTRAINT chk_dust_detail_amounts CHECK (
        amount > 0 AND transfered_amount >= 0 AND service_charge_amount >= 0
    )
);

CREATE INDEX IF NOT EXISTS idx_dust_conversion_details_conversion
    ON dust_conversion_details (conversion_id);

COMMENT ON TABLE dust_conversions IS
    'LOCAL dust→BNB conversions; Binance Spot dribblet / dust transfer projection';
COMMENT ON TABLE dust_asset_rates IS
    'LOCAL simulated dust exchange rates; not live market quotes';
