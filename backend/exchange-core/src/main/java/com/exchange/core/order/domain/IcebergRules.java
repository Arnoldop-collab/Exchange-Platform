package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.PreTradeFilters;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot iceberg validation: {@code icebergQty} with {@code ICEBERG_PARTS}.
 *
 * <p>Parts = CEIL(quantity / icebergQty) must be ≤ filter limit. Non-LIMIT_MAKER icebergs require
 * {@code timeInForce=GTC}.
 */
public final class IcebergRules {

    /** LOCAL default ICEBERG_PARTS.limit */
    public static final int DEFAULT_PARTS_LIMIT = 10;

    /** LOCAL default MAX_NUM_ICEBERG_ORDERS.maxNumIcebergOrders */
    public static final int DEFAULT_MAX_NUM_ICEBERG_ORDERS = 5;

    private IcebergRules() {}

    public static boolean isIcebergEligibleType(String type) {
        if (type == null) {
            return false;
        }
        String t = type.toUpperCase();
        return "LIMIT".equals(t)
                || "LIMIT_MAKER".equals(t)
                || "STOP_LOSS_LIMIT".equals(t)
                || "TAKE_PROFIT_LIMIT".equals(t);
    }

    public static BigDecimal validateAndCanonical(
            SymbolRules rules, String type, String tif, BigDecimal quantity, BigDecimal icebergQty) {
        if (icebergQty == null) {
            return null;
        }
        if (icebergQty.signum() <= 0) {
            throw new BusinessException(
                    "ICEBERG_QTY", "icebergQty must be positive", HttpStatus.BAD_REQUEST);
        }
        if (!isIcebergEligibleType(type)) {
            throw new BusinessException(
                    "ICEBERG_QTY",
                    "icebergQty only valid on LIMIT / LIMIT_MAKER / stop-limit types",
                    HttpStatus.BAD_REQUEST);
        }
        String t = type.toUpperCase();
        if (!"LIMIT_MAKER".equals(t) && (tif == null || !"GTC".equalsIgnoreCase(tif.trim()))) {
            throw new BusinessException(
                    "UNSUPPORTED_TIF", "Iceberg orders require timeInForce=GTC", HttpStatus.BAD_REQUEST);
        }
        if (quantity == null || quantity.signum() <= 0) {
            throw new BusinessException("INVALID_ORDER", "quantity required for iceberg", HttpStatus.BAD_REQUEST);
        }
        if (icebergQty.compareTo(quantity) >= 0) {
            throw new BusinessException(
                    "ICEBERG_QTY", "icebergQty must be less than quantity", HttpStatus.BAD_REQUEST);
        }
        if (icebergQty.compareTo(rules.minQty()) < 0) {
            throw new BusinessException(
                    "LOT_SIZE", "icebergQty below minQty", HttpStatus.BAD_REQUEST);
        }
        BigDecimal step = rules.qtyStep();
        BigDecimal[] div = icebergQty.divideAndRemainder(step);
        if (div[1].signum() != 0) {
            throw new BusinessException(
                    "LOT_SIZE", "icebergQty not multiple of stepSize", HttpStatus.BAD_REQUEST);
        }

        int parts = quantity.divide(icebergQty, 0, RoundingMode.UP).intValue();
        if (parts > DEFAULT_PARTS_LIMIT) {
            throw new BusinessException(
                    "ICEBERG_PARTS",
                    "iceberg parts " + parts + " exceeds limit " + DEFAULT_PARTS_LIMIT,
                    HttpStatus.BAD_REQUEST);
        }
        try {
            return PreTradeFilters.canonicalQty(rules, icebergQty);
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    "FILTER_FAILURE", "icebergQty scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
        }
    }
}
