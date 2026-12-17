-- M74: LOCAL deposit addresses (Binance capital/deposit/address); no mainnet custody

CREATE TABLE IF NOT EXISTS capital_deposit_addresses (
    account_id   UUID NOT NULL REFERENCES accounts(id),
    asset_code   VARCHAR(16) NOT NULL REFERENCES assets(code),
    network      VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    address      VARCHAR(128) NOT NULL,
    address_tag  VARCHAR(64) NOT NULL DEFAULT '',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, asset_code, network)
);

COMMENT ON TABLE capital_deposit_addresses IS
    'LOCAL simulated deposit addresses; real chain deposit remains disabled';
