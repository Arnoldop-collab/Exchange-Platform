-- M75: persist scheduled / manual reconciliation runs (ARCH-009)

CREATE TABLE IF NOT EXISTS reconciliation_runs (
    id              BIGSERIAL PRIMARY KEY,
    balanced        BOOLEAN NOT NULL,
    finding_count   INT NOT NULL,
    trigger_source  VARCHAR(32) NOT NULL,
    findings_json   TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_reconciliation_runs_created
    ON reconciliation_runs (created_at DESC);

COMMENT ON TABLE reconciliation_runs IS
    'Append-only reconciliation run results; never mutates ledger';
