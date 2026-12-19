-- M107: align capital_deposit_arrivals.status with Binance deposit hisrec enum
-- 0 pending / 1 success / 2 rejected / 6 credited-locked / 7 wrong / 8 waiting confirm

ALTER TABLE capital_deposit_arrivals
    DROP CONSTRAINT IF EXISTS chk_capital_deposit_arrivals_status;

ALTER TABLE capital_deposit_arrivals
    ADD CONSTRAINT chk_capital_deposit_arrivals_status
        CHECK (status IN (0, 1, 2, 6, 7, 8));

COMMENT ON COLUMN capital_deposit_arrivals.status IS
    'Binance deposit hisrec status: 0/1/2/6/7/8';
