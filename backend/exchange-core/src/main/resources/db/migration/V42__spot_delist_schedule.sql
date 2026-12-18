-- M87: Binance Spot–style delist schedule (LOCAL MARKET_DATA + trading gate)

CREATE TABLE IF NOT EXISTS spot_delist_schedules (
    id              UUID PRIMARY KEY,
    delist_time_ms  BIGINT NOT NULL,
    applied         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS spot_delist_schedule_symbols (
    schedule_id  UUID NOT NULL REFERENCES spot_delist_schedules(id) ON DELETE CASCADE,
    symbol       VARCHAR(32) NOT NULL REFERENCES symbols(symbol),
    PRIMARY KEY (schedule_id, symbol)
);

CREATE INDEX IF NOT EXISTS idx_spot_delist_schedules_time
    ON spot_delist_schedules (delist_time_ms);

CREATE INDEX IF NOT EXISTS idx_spot_delist_schedules_applied
    ON spot_delist_schedules (applied, delist_time_ms);

COMMENT ON TABLE spot_delist_schedules IS
    'LOCAL Spot delist schedule; when due, symbols.status→BREAK and open orders canceled';
