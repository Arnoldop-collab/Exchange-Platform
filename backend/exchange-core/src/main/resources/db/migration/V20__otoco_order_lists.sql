-- M54: Binance Spot–style OTOCO (one-triggers-one-cancels-the-other) contingency type

ALTER TABLE order_lists DROP CONSTRAINT IF EXISTS ck_order_lists_type;
ALTER TABLE order_lists
    ADD CONSTRAINT ck_order_lists_type CHECK (contingency_type IN ('OCO', 'OTO', 'OTOCO'));
