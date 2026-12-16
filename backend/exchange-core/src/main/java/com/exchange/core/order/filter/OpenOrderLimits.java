package com.exchange.core.order.filter;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.domain.StopTriggerRules;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot–style open-order caps (MAX_NUM_ORDERS / MAX_NUM_ALGO_ORDERS /
 * MAX_NUM_ICEBERG_ORDERS). Counts are supplied by OMS; this type only enforces the inequality.
 */
public final class OpenOrderLimits {

    private OpenOrderLimits() {}

    public static boolean isAlgoType(String type) {
        return StopTriggerRules.isStopType(type);
    }

    /**
     * @param openCount current open orders (PENDING_TRIGGER / NEW / PARTIALLY_FILLED)
     * @param algoCount current open algo orders among those
     * @param additionalOpen orders about to be accepted (1 for place, 2 for OCO)
     * @param additionalAlgo algo legs about to be accepted
     */
    public static void assertWithinLimits(
            SymbolRules rules, int openCount, int algoCount, int additionalOpen, int additionalAlgo) {
        if (rules.maxNumOrders() > 0 && openCount + additionalOpen > rules.maxNumOrders()) {
            throw new BusinessException(
                    "MAX_NUM_ORDERS",
                    "Open orders exceed MAX_NUM_ORDERS (" + rules.maxNumOrders() + ")",
                    HttpStatus.BAD_REQUEST);
        }
        if (rules.maxNumAlgoOrders() > 0 && algoCount + additionalAlgo > rules.maxNumAlgoOrders()) {
            throw new BusinessException(
                    "MAX_NUM_ALGO_ORDERS",
                    "Open algo orders exceed MAX_NUM_ALGO_ORDERS (" + rules.maxNumAlgoOrders() + ")",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * @param openIceberg current open orders with {@code iceberg_qty IS NOT NULL}
     * @param additionalIceberg iceberg legs about to be accepted
     * @param maxNumIcebergOrders filter limit (≤0 disables)
     */
    public static void assertIcebergWithinLimit(int openIceberg, int additionalIceberg, int maxNumIcebergOrders) {
        if (maxNumIcebergOrders > 0 && additionalIceberg > 0
                && openIceberg + additionalIceberg > maxNumIcebergOrders) {
            throw new BusinessException(
                    "MAX_NUM_ICEBERG_ORDERS",
                    "Open iceberg orders exceed MAX_NUM_ICEBERG_ORDERS (" + maxNumIcebergOrders + ")",
                    HttpStatus.BAD_REQUEST);
        }
    }
}
