-- M53: Binance Spot–style OTO (one-triggers-the-other) contingency type

ALTER TABLE order_lists DROP CONSTRAINT IF EXISTS ck_order_lists_type;
ALTER TABLE order_lists
    ADD CONSTRAINT ck_order_lists_type CHECK (contingency_type IN ('OCO', 'OTO'));
