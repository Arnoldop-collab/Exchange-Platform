-- M101: LOCAL capital network withdrawFee + estimatedArrivalTime (Binance networkList)

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS withdraw_fee NUMERIC(36, 18) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS estimated_arrival_time INTEGER NOT NULL DEFAULT 0;

ALTER TABLE capital_network_limits
    DROP CONSTRAINT IF EXISTS chk_capital_network_limits_fee_arrival;

ALTER TABLE capital_network_limits
    ADD CONSTRAINT chk_capital_network_limits_fee_arrival CHECK (
        withdraw_fee >= 0 AND estimated_arrival_time >= 0
    );

UPDATE capital_network_limits
SET withdraw_fee = 1, estimated_arrival_time = 5
WHERE asset_code = 'USDT';

UPDATE capital_network_limits
SET withdraw_fee = 0.0005, estimated_arrival_time = 30
WHERE asset_code = 'BTC';

UPDATE capital_network_limits
SET withdraw_fee = 0.005, estimated_arrival_time = 15
WHERE asset_code = 'ETH';

UPDATE capital_network_limits
SET withdraw_fee = 0.0005, estimated_arrival_time = 5
WHERE asset_code = 'BNB';

COMMENT ON COLUMN capital_network_limits.withdraw_fee IS
    'Binance capital/config networkList.withdrawFee (LOCAL reference; mainnet withdraw disabled)';
COMMENT ON COLUMN capital_network_limits.estimated_arrival_time IS
    'Binance capital/config networkList.estimatedArrivalTime (minutes)';
