-- M103: LOCAL capital network depositEnable / withdrawEnable / busy (Binance networkList)

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS deposit_enable BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS withdraw_enable BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS busy BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN capital_network_limits.deposit_enable IS
    'Binance networkList.depositEnable — LOCAL credit paths gated when false';
COMMENT ON COLUMN capital_network_limits.withdraw_enable IS
    'Binance networkList.withdrawEnable — LOCAL withdraw paths gated when false (mainnet signing still off)';
COMMENT ON COLUMN capital_network_limits.busy IS
    'Binance networkList.busy — network maintenance; blocks LOCAL deposit and withdraw';
