-- M116: Binance getall networkList.name + coin isLegalMoney

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS network_name VARCHAR(128) NOT NULL DEFAULT 'Local Simulated Network';

COMMENT ON COLUMN capital_network_limits.network_name IS
    'Binance networkList.name display label (e.g. BNB Smart Chain (BEP20))';

UPDATE capital_network_limits
SET network_name = 'Local Simulated Network',
    updated_at = NOW()
WHERE network = 'LOCAL' AND (network_name IS NULL OR network_name = '');

UPDATE capital_network_limits
SET network_name = 'Local Simulated Network (USDT)',
    updated_at = NOW()
WHERE asset_code = 'USDT' AND network = 'LOCAL';

ALTER TABLE assets
    ADD COLUMN IF NOT EXISTS is_legal_money BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN assets.is_legal_money IS
    'Binance capital/config/getall isLegalMoney (fiat); LOCAL crypto assets stay false';
