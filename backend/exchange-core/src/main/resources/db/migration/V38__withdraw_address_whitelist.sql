-- M82: LOCAL withdraw address whitelist (Binance capital/withdraw/address/list)
-- Mainnet withdraw signing remains disabled; whitelist gates LOCAL simulate withdraw when address provided.

CREATE TABLE IF NOT EXISTS capital_withdraw_addresses (
    id            BIGSERIAL PRIMARY KEY,
    account_id    UUID NOT NULL REFERENCES accounts(id),
    coin          VARCHAR(16) NOT NULL REFERENCES assets(code),
    network       VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    address       VARCHAR(256) NOT NULL,
    address_tag   VARCHAR(128) NOT NULL DEFAULT '',
    name          VARCHAR(64) NOT NULL DEFAULT '',
    origin        VARCHAR(128) NOT NULL DEFAULT '',
    origin_type   VARCHAR(64) NOT NULL DEFAULT 'others',
    white_status  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_withdraw_addr_account_coin_net_addr
        UNIQUE (account_id, coin, network, address, address_tag)
);

CREATE INDEX IF NOT EXISTS idx_withdraw_addr_account
    ON capital_withdraw_addresses (account_id, coin);

COMMENT ON TABLE capital_withdraw_addresses IS
    'LOCAL withdraw address whitelist; mainnet custody withdraw remains disabled';
