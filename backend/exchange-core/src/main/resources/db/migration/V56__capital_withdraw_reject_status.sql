-- M111: allow Binance withdraw status 3 (Rejected) for LOCAL Pending Top-Up rejection drills

ALTER TABLE capital_withdraw_applies
    DROP CONSTRAINT IF EXISTS chk_withdraw_apply_status;

ALTER TABLE capital_withdraw_applies
    ADD CONSTRAINT chk_withdraw_apply_status CHECK (status IN (1, 3, 6, 7));

COMMENT ON COLUMN capital_withdraw_applies.status IS
    'Binance withdraw status: 1=Cancelled, 3=Rejected, 6=Completed, 7=Pending Top-Up';
