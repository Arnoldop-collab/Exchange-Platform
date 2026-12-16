-- M60: Binance Spot OPOCO (One-Pays-the-Other + OCO pending pair)

ALTER TABLE order_lists DROP CONSTRAINT IF EXISTS ck_order_lists_type;
ALTER TABLE order_lists
    ADD CONSTRAINT ck_order_lists_type CHECK (contingency_type IN ('OCO', 'OTO', 'OTOCO', 'OPO', 'OPOCO'));
