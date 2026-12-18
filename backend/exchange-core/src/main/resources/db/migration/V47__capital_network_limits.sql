-- M95: LOCAL per-asset capital network thresholds (withdrawInternalMin / depositDust)

CREATE TABLE IF NOT EXISTS capital_network_limits (
    asset_code              VARCHAR(16) PRIMARY KEY REFERENCES assets(code),
    network                 VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    withdraw_internal_min   NUMERIC(36, 18) NOT NULL DEFAULT 0,
    deposit_dust            NUMERIC(36, 18) NOT NULL DEFAULT 0,
    withdraw_min            NUMERIC(36, 18) NOT NULL DEFAULT 0,
    withdraw_max            NUMERIC(36, 18) NOT NULL DEFAULT 9999999999,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_capital_network_limits_network CHECK (network = 'LOCAL'),
    CONSTRAINT chk_capital_network_limits_nonneg CHECK (
        withdraw_internal_min >= 0 AND deposit_dust >= 0 AND withdraw_min >= 0 AND withdraw_max > 0
    )
);

INSERT INTO capital_network_limits (asset_code, withdraw_internal_min, deposit_dust, withdraw_min, withdraw_max)
VALUES
    ('USDT', 1,            0.01, 1,            9999999999),
    ('BTC',  0.0001,       0.000001, 0.0001,   9999999999),
    ('ETH',  0.001,        0.00001, 0.001,     9999999999),
    ('BNB',  0.01,         0.0001, 0.01,       9999999999)
ON CONFLICT (asset_code) DO NOTHING;

COMMENT ON TABLE capital_network_limits IS
    'LOCAL Spot capital/config network thresholds; withdrawInternalMin gates Fast Withdraw (transferType=1)';
