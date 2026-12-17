-- M70: Binance Spot account-level MAX_ASSET (visible only via GET /myFilters)

CREATE TABLE IF NOT EXISTS account_max_asset_filters (
    account_id  UUID NOT NULL REFERENCES accounts(id),
    asset_code  VARCHAR(16) NOT NULL REFERENCES assets(code),
    max_qty     NUMERIC(36, 18) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (account_id, asset_code),
    CONSTRAINT chk_account_max_asset_qty CHECK (max_qty > 0)
);

COMMENT ON TABLE account_max_asset_filters IS
    'Account-specific MAX_ASSET limits (Binance myFilters assetFilters); not in exchangeInfo';
