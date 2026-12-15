-- M14: optional IP allowlist for API keys (Binance Spot–style restriction).
-- Empty string means unrestricted. Comma-separated exact IPv4/IPv6 literals (LOCAL).

ALTER TABLE api_keys
    ADD COLUMN IF NOT EXISTS ip_allowlist TEXT NOT NULL DEFAULT '';

COMMENT ON COLUMN api_keys.ip_allowlist IS 'Comma-separated client IPs; empty = allow all';
