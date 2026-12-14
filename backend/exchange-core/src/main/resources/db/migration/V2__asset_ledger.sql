-- M2: assets, double-entry ledger, balance projection, reservations

CREATE TABLE IF NOT EXISTS assets (
    code             VARCHAR(16) PRIMARY KEY,
    name             VARCHAR(64) NOT NULL,
    precision_scale  INT NOT NULL,
    status           VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS ledger_accounts (
    id                UUID PRIMARY KEY,
    account_code      VARCHAR(128) NOT NULL,
    owner_account_id  UUID NULL REFERENCES accounts(id),
    account_class     VARCHAR(32) NOT NULL,
    asset_code        VARCHAR(16) NOT NULL REFERENCES assets(code),
    mode              VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_ledger_accounts_code UNIQUE (account_code)
);

CREATE TABLE IF NOT EXISTS ledger_transactions (
    id               UUID PRIMARY KEY,
    biz_type         VARCHAR(32) NOT NULL,
    biz_id           VARCHAR(64) NOT NULL,
    idempotency_key  VARCHAR(128) NOT NULL,
    memo             VARCHAR(255),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_ledger_tx_idempotency UNIQUE (idempotency_key)
);

CREATE TABLE IF NOT EXISTS ledger_entries (
    id                 BIGSERIAL PRIMARY KEY,
    tx_id              UUID NOT NULL REFERENCES ledger_transactions(id),
    ledger_account_id  UUID NOT NULL REFERENCES ledger_accounts(id),
    asset_code         VARCHAR(16) NOT NULL REFERENCES assets(code),
    debit              NUMERIC(36, 18) NOT NULL DEFAULT 0,
    credit             NUMERIC(36, 18) NOT NULL DEFAULT 0,
    CONSTRAINT chk_ledger_entry_non_negative CHECK (debit >= 0 AND credit >= 0),
    CONSTRAINT chk_ledger_entry_one_side CHECK (
        (debit > 0 AND credit = 0) OR (credit > 0 AND debit = 0)
    )
);

CREATE INDEX IF NOT EXISTS idx_ledger_entries_tx ON ledger_entries(tx_id);
CREATE INDEX IF NOT EXISTS idx_ledger_accounts_owner ON ledger_accounts(owner_account_id);

CREATE TABLE IF NOT EXISTS account_balances (
    account_id   UUID NOT NULL REFERENCES accounts(id),
    asset_code   VARCHAR(16) NOT NULL REFERENCES assets(code),
    available    NUMERIC(36, 18) NOT NULL DEFAULT 0,
    frozen       NUMERIC(36, 18) NOT NULL DEFAULT 0,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, asset_code),
    CONSTRAINT chk_balance_available_non_negative CHECK (available >= 0),
    CONSTRAINT chk_balance_frozen_non_negative CHECK (frozen >= 0)
);

CREATE TABLE IF NOT EXISTS balance_reservations (
    id               UUID PRIMARY KEY,
    account_id       UUID NOT NULL REFERENCES accounts(id),
    asset_code       VARCHAR(16) NOT NULL REFERENCES assets(code),
    amount           NUMERIC(36, 18) NOT NULL,
    remaining        NUMERIC(36, 18) NOT NULL,
    status           VARCHAR(16) NOT NULL,
    biz_type         VARCHAR(32) NOT NULL,
    biz_id           VARCHAR(64) NOT NULL,
    idempotency_key  VARCHAR(128) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_reservation_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_reservation_amounts CHECK (amount > 0 AND remaining >= 0 AND remaining <= amount)
);

CREATE INDEX IF NOT EXISTS idx_reservations_account ON balance_reservations(account_id, status);

INSERT INTO assets (code, name, precision_scale, status) VALUES
    ('USDT', 'Tether USD', 8, 'ENABLED'),
    ('BTC', 'Bitcoin', 8, 'ENABLED'),
    ('ETH', 'Ethereum', 8, 'ENABLED')
ON CONFLICT (code) DO NOTHING;

-- System book accounts (mode LOCAL)
INSERT INTO ledger_accounts (id, account_code, owner_account_id, account_class, asset_code, mode)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'SYS:HOT_WALLET_SIM:USDT:LOCAL', NULL, 'HOT_WALLET_SIM', 'USDT', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000002', 'SYS:HOT_WALLET_SIM:BTC:LOCAL', NULL, 'HOT_WALLET_SIM', 'BTC', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000003', 'SYS:HOT_WALLET_SIM:ETH:LOCAL', NULL, 'HOT_WALLET_SIM', 'ETH', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000010', 'SYS:FEE_REVENUE:USDT:LOCAL', NULL, 'FEE_REVENUE', 'USDT', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000011', 'SYS:FEE_REVENUE:BTC:LOCAL', NULL, 'FEE_REVENUE', 'BTC', 'LOCAL'),
    ('00000000-0000-0000-0000-000000000012', 'SYS:FEE_REVENUE:ETH:LOCAL', NULL, 'FEE_REVENUE', 'ETH', 'LOCAL')
ON CONFLICT (account_code) DO NOTHING;
