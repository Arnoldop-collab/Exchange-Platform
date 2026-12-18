-- M92: Fast Withdraw Switch preference (Binance POST enable/disableFastWithdrawSwitch)

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS fast_withdraw_enabled BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE capital_withdraw_applies
    ADD COLUMN IF NOT EXISTS fast_withdraw BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN accounts.fast_withdraw_enabled IS
    'LOCAL preference for Fast Withdraw Switch (Binance enable/disableFastWithdrawSwitch); does not enable mainnet custody';
COMMENT ON COLUMN capital_withdraw_applies.fast_withdraw IS
    'True when apply ran with Fast Withdraw Switch on (LOCAL internal-style projection; transferType=1)';
