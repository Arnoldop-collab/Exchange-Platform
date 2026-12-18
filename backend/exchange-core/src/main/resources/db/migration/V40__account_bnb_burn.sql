-- M85: Binance Spot–style BNB Burn preference (LOCAL; fee-asset settlement unchanged)

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS spot_bnb_burn BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS interest_bnb_burn BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN accounts.spot_bnb_burn IS 'When true, account prefers BNB for Spot trading fees (commission discount projection; settlement fee asset unchanged in M85)';
COMMENT ON COLUMN accounts.interest_bnb_burn IS 'When true, prefer BNB for margin interest (stored only; no margin product in LOCAL Spot)';
