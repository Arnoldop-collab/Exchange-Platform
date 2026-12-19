-- M114: Binance networkList.contractAddress / contractAddressUrl on capital/config/getall

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS contract_address VARCHAR(128) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS contract_address_url VARCHAR(256) NOT NULL DEFAULT '';

COMMENT ON COLUMN capital_network_limits.contract_address IS
    'Binance networkList.contractAddress; empty for native/LOCAL coins without token contract';
COMMENT ON COLUMN capital_network_limits.contract_address_url IS
    'Binance networkList.contractAddressUrl explorer prefix; LOCAL uses local://explorer/token/';

-- Seed: USDT as LOCAL token contract; native BTC/ETH/BNB stay empty.
UPDATE capital_network_limits
SET contract_address = 'LOCAL-USDT-CONTRACT',
    contract_address_url = 'local://explorer/token/',
    updated_at = NOW()
WHERE asset_code = 'USDT' AND network = 'LOCAL';
