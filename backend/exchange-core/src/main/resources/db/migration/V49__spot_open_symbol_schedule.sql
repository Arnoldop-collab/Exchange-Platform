-- M98: Binance Spot–style open-symbol-list (LOCAL MARKET_DATA + trading gate)

CREATE TABLE IF NOT EXISTS spot_open_schedules (
    id              UUID PRIMARY KEY,
    open_time_ms    BIGINT NOT NULL,
    applied         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS spot_open_schedule_symbols (
    schedule_id  UUID NOT NULL REFERENCES spot_open_schedules(id) ON DELETE CASCADE,
    symbol       VARCHAR(32) NOT NULL REFERENCES symbols(symbol),
    PRIMARY KEY (schedule_id, symbol)
);

CREATE INDEX IF NOT EXISTS idx_spot_open_schedules_time
    ON spot_open_schedules (open_time_ms);

CREATE INDEX IF NOT EXISTS idx_spot_open_schedules_applied
    ON spot_open_schedules (applied, open_time_ms);

COMMENT ON TABLE spot_open_schedules IS
    'LOCAL Spot open-symbol schedule; when due, symbols.status→TRADING';
