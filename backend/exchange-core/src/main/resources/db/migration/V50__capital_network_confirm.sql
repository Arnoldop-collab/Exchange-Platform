-- M99: LOCAL capital network deposit confirmation thresholds (minConfirm / unLockConfirm)

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS min_confirm INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS unlock_confirm INTEGER NOT NULL DEFAULT 0;

ALTER TABLE capital_network_limits
    DROP CONSTRAINT IF EXISTS chk_capital_network_limits_confirm;

ALTER TABLE capital_network_limits
    ADD CONSTRAINT chk_capital_network_limits_confirm CHECK (
        min_confirm >= 0 AND unlock_confirm >= 0
    );

UPDATE capital_network_limits SET min_confirm = 1, unlock_confirm = 0 WHERE asset_code = 'USDT';
UPDATE capital_network_limits SET min_confirm = 2, unlock_confirm = 3 WHERE asset_code = 'BTC';
UPDATE capital_network_limits SET min_confirm = 12, unlock_confirm = 12 WHERE asset_code = 'ETH';
UPDATE capital_network_limits SET min_confirm = 15, unlock_confirm = 0 WHERE asset_code = 'BNB';

COMMENT ON COLUMN capital_network_limits.min_confirm IS
    'Binance capital/config networkList.minConfirm — required confirms for credit';
COMMENT ON COLUMN capital_network_limits.unlock_confirm IS
    'Binance capital/config networkList.unLockConfirm — confirms to unlock withdraw';
