-- M86: Spot withdraw quota + account VIP projection (LOCAL)

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS vip_level INT NOT NULL DEFAULT 0;

ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS withdraw_quota_usd NUMERIC(36, 8) NOT NULL DEFAULT 10000;

COMMENT ON COLUMN accounts.vip_level IS 'LOCAL VIP level projected by GET /account/info (default 0)';
COMMENT ON COLUMN accounts.withdraw_quota_usd IS 'LOCAL 24h withdraw quota in USD (Binance wdQuota); default 10000';
