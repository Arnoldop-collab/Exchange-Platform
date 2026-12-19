-- M104: LOCAL capital network withdrawIntegerMultiple + denomination (Binance networkList)

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS withdraw_integer_multiple NUMERIC(36, 18) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS denomination BIGINT NOT NULL DEFAULT 1;

ALTER TABLE capital_network_limits
    DROP CONSTRAINT IF EXISTS chk_capital_network_limits_step_denom;

ALTER TABLE capital_network_limits
    ADD CONSTRAINT chk_capital_network_limits_step_denom CHECK (
        withdraw_integer_multiple >= 0 AND denomination >= 1
    );

UPDATE capital_network_limits
SET withdraw_integer_multiple = 0.01, denomination = 1
WHERE asset_code = 'USDT';

UPDATE capital_network_limits
SET withdraw_integer_multiple = 0.00000001, denomination = 1
WHERE asset_code = 'BTC';

UPDATE capital_network_limits
SET withdraw_integer_multiple = 0.00000001, denomination = 1
WHERE asset_code = 'ETH';

UPDATE capital_network_limits
SET withdraw_integer_multiple = 0.00000001, denomination = 1
WHERE asset_code = 'BNB';

COMMENT ON COLUMN capital_network_limits.withdraw_integer_multiple IS
    'Binance networkList.withdrawIntegerMultiple — withdraw amount must be an integer multiple when > 0';
COMMENT ON COLUMN capital_network_limits.denomination IS
    'Binance networkList.denomination — display scale factor (1 listed unit = N base units)';
