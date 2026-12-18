-- M90: Withdraw status lifecycle for LOCAL cancel (Binance status 7 Pending Top-Up → 1 Cancelled)

ALTER TABLE capital_withdraw_applies
    ADD COLUMN IF NOT EXISTS amount NUMERIC(36, 18);

ALTER TABLE capital_withdraw_applies
    ADD COLUMN IF NOT EXISTS status SMALLINT NOT NULL DEFAULT 6;

ALTER TABLE capital_withdraw_applies
    ADD COLUMN IF NOT EXISTS cancel_ledger_tx_id UUID;

ALTER TABLE capital_withdraw_applies
    DROP CONSTRAINT IF EXISTS chk_withdraw_apply_status;

ALTER TABLE capital_withdraw_applies
    ADD CONSTRAINT chk_withdraw_apply_status CHECK (status IN (1, 6, 7));

COMMENT ON COLUMN capital_withdraw_applies.status IS
    'Binance withdraw status: 1=Cancelled, 6=Completed, 7=Pending Top-Up (LOCAL cancelable)';
COMMENT ON COLUMN capital_withdraw_applies.amount IS
    'Withdraw amount for cancel reverse; backfilled null for legacy rows';
COMMENT ON COLUMN capital_withdraw_applies.cancel_ledger_tx_id IS
    'Reversing DEPOSIT_SIM tx when status 7 is cancelled';
