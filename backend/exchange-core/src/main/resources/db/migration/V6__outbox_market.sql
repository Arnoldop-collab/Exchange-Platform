-- M6: transactional outbox + market data projections (LOCAL source)

CREATE TABLE IF NOT EXISTS outbox_events (
    id              BIGSERIAL PRIMARY KEY,
    event_id        UUID NOT NULL,
    aggregate_type  VARCHAR(32) NOT NULL,
    aggregate_id    VARCHAR(64) NOT NULL,
    event_type      VARCHAR(64) NOT NULL,
    payload         JSONB NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ,
    CONSTRAINT uk_outbox_event_id UNIQUE (event_id)
);

CREATE INDEX IF NOT EXISTS idx_outbox_unpublished
    ON outbox_events (id)
    WHERE published_at IS NULL;

CREATE TABLE IF NOT EXISTS inbox_events (
    consumer_name   VARCHAR(64) NOT NULL,
    event_id        UUID NOT NULL,
    processed_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (consumer_name, event_id)
);

CREATE TABLE IF NOT EXISTS market_ticker (
    symbol          VARCHAR(32) PRIMARY KEY,
    source          VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    last_price      NUMERIC(36, 18) NOT NULL,
    bid_price       NUMERIC(36, 18),
    ask_price       NUMERIC(36, 18),
    high_24h        NUMERIC(36, 18),
    low_24h         NUMERIC(36, 18),
    volume_24h      NUMERIC(36, 18) NOT NULL DEFAULT 0,
    quote_volume_24h NUMERIC(36, 18) NOT NULL DEFAULT 0,
    open_24h        NUMERIC(36, 18),
    price_change    NUMERIC(36, 18),
    price_change_percent NUMERIC(18, 8),
    trade_count_24h BIGINT NOT NULL DEFAULT 0,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS market_trade_tape (
    id              BIGSERIAL PRIMARY KEY,
    trade_id        VARCHAR(64) NOT NULL,
    symbol          VARCHAR(32) NOT NULL,
    source          VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    price           NUMERIC(36, 18) NOT NULL,
    qty             NUMERIC(36, 18) NOT NULL,
    quote_qty       NUMERIC(36, 18) NOT NULL,
    is_buyer_maker  BOOLEAN NOT NULL,
    sequence_id     BIGINT NOT NULL,
    traded_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_market_tape_trade UNIQUE (trade_id)
);

CREATE INDEX IF NOT EXISTS idx_market_tape_symbol_time
    ON market_trade_tape (symbol, traded_at DESC);

CREATE TABLE IF NOT EXISTS market_klines (
    symbol          VARCHAR(32) NOT NULL,
    interval        VARCHAR(8) NOT NULL,
    open_time       TIMESTAMPTZ NOT NULL,
    source          VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    open            NUMERIC(36, 18) NOT NULL,
    high            NUMERIC(36, 18) NOT NULL,
    low             NUMERIC(36, 18) NOT NULL,
    close           NUMERIC(36, 18) NOT NULL,
    volume          NUMERIC(36, 18) NOT NULL DEFAULT 0,
    quote_volume    NUMERIC(36, 18) NOT NULL DEFAULT 0,
    trade_count     INT NOT NULL DEFAULT 0,
    closed          BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (symbol, interval, open_time)
);
