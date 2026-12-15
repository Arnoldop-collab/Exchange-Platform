-- M19: Binance Spot–style OCO (one-cancels-the-other) order lists

CREATE TABLE IF NOT EXISTS order_lists (
    id                    BIGSERIAL PRIMARY KEY,
    account_id            UUID NOT NULL REFERENCES accounts(id),
    symbol               VARCHAR(32) NOT NULL,
    list_client_order_id  VARCHAR(64) NOT NULL,
    contingency_type      VARCHAR(16) NOT NULL DEFAULT 'OCO',
    list_status           VARCHAR(32) NOT NULL DEFAULT 'EXECUTING',
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_order_lists_account_client UNIQUE (account_id, list_client_order_id),
    CONSTRAINT ck_order_lists_type CHECK (contingency_type IN ('OCO')),
    CONSTRAINT ck_order_lists_status CHECK (list_status IN ('EXECUTING', 'ALL_DONE'))
);

CREATE INDEX IF NOT EXISTS idx_order_lists_account ON order_lists(account_id, id DESC);

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS order_list_id BIGINT REFERENCES order_lists(id);

CREATE INDEX IF NOT EXISTS idx_orders_list ON orders(order_list_id) WHERE order_list_id IS NOT NULL;
