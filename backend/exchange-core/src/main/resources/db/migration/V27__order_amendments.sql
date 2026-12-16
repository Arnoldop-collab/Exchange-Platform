-- M67: Binance Spot order amend keep-priority audit (GET /order/amendments)

CREATE TABLE IF NOT EXISTS order_amendments (
    id                   BIGSERIAL PRIMARY KEY,
    order_id             BIGINT NOT NULL REFERENCES orders(id),
    account_id           UUID NOT NULL REFERENCES accounts(id),
    symbol               VARCHAR(32) NOT NULL,
    orig_client_order_id VARCHAR(64) NOT NULL,
    new_client_order_id  VARCHAR(64) NOT NULL,
    orig_qty             NUMERIC(36, 18) NOT NULL,
    new_qty              NUMERIC(36, 18) NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_order_amendments_qty CHECK (new_qty > 0 AND new_qty < orig_qty)
);

CREATE INDEX IF NOT EXISTS idx_order_amendments_order_id
    ON order_amendments (order_id, id);

CREATE INDEX IF NOT EXISTS idx_order_amendments_account_symbol
    ON order_amendments (account_id, symbol, order_id, id);

COMMENT ON TABLE order_amendments IS 'Keep-priority amend audit (Binance GET /api/v3/order/amendments)';
