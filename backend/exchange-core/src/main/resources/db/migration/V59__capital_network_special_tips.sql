-- M115: Binance networkList.specialTips / specialWithdrawTips; resetAddressStatus removed (2024-04-08)

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS special_tips VARCHAR(512) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS special_withdraw_tips VARCHAR(512) NOT NULL DEFAULT '';

COMMENT ON COLUMN capital_network_limits.special_tips IS
    'Binance networkList.specialTips (deposit/network guidance)';
COMMENT ON COLUMN capital_network_limits.special_withdraw_tips IS
    'Binance networkList.specialWithdrawTips (withdraw guidance)';

UPDATE capital_network_limits
SET special_tips = 'LOCAL simulated network only',
    special_withdraw_tips = '',
    updated_at = NOW()
WHERE network = 'LOCAL' AND special_tips = '';

UPDATE capital_network_limits
SET special_tips = 'LOCAL USDT: memo not required unless withdrawTag is enabled',
    special_withdraw_tips = 'Mainnet signing disabled; LOCAL apply only',
    updated_at = NOW()
WHERE asset_code = 'USDT' AND network = 'LOCAL';
