-- M105: LOCAL capital network withdrawTag / sameAddress (Binance networkList memo/tag gate)

ALTER TABLE capital_network_limits
    ADD COLUMN IF NOT EXISTS withdraw_tag BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN capital_network_limits.withdraw_tag IS
    'Binance networkList.withdrawTag (sameAddress mirror) — true requires addressTag memo';

-- LOCAL demo: no coin requires tag by default (all false).
UPDATE capital_network_limits SET withdraw_tag = FALSE;
