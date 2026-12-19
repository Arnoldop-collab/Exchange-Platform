-- M113: Spot asset tags (Binance GET /sapi/v1/spot/asset/tags)

CREATE TABLE IF NOT EXISTS asset_spot_tags (
    asset_code  VARCHAR(16) NOT NULL REFERENCES assets(code),
    tag         VARCHAR(64) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (asset_code, tag),
    CONSTRAINT chk_asset_spot_tags_tag CHECK (tag <> '' AND tag = btrim(tag))
);

CREATE INDEX IF NOT EXISTS idx_asset_spot_tags_tag ON asset_spot_tags (tag);

COMMENT ON TABLE asset_spot_tags IS
    'LOCAL Spot MARKET_DATA asset tags; OR-filter via GET /spot/asset/tags?tag=';

INSERT INTO asset_spot_tags (asset_code, tag)
VALUES
    ('BTC', 'Layer1_Layer2'),
    ('ETH', 'Layer1_Layer2'),
    ('BNB', 'Layer1_Layer2'),
    ('BNB', 'BSC'),
    ('USDT', 'Stablecoin')
ON CONFLICT (asset_code, tag) DO NOTHING;
