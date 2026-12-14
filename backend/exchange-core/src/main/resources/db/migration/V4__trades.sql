CREATE TABLE IF NOT EXISTS trades (
    id                BIGSERIAL PRIMARY KEY,
    trade_id          VARCHAR(64) NOT NULL,
    symbol            VARCHAR(32) NOT NULL,
    price             NUMERIC(36, 18) NOT NULL,
    qty               NUMERIC(36, 18) NOT NULL,
    maker_order_id    BIGINT NOT NULL REFERENCES orders(id),
    taker_order_id    BIGINT NOT NULL REFERENCES orders(id),
    maker_account_id  UUID NOT NULL,
    taker_account_id  UUID NOT NULL,
    taker_side        VARCHAR(8) NOT NULL,
    sequence_id       BIGINT NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_trades_trade_id UNIQUE (trade_id)
);

CREATE INDEX IF NOT EXISTS idx_trades_symbol_seq ON trades(symbol, sequence_id);
CREATE INDEX IF NOT EXISTS idx_trades_maker ON trades(maker_order_id);
CREATE INDEX IF NOT EXISTS idx_trades_taker ON trades(taker_order_id);
