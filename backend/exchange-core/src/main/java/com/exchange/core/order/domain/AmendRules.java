package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.PreTradeFilters;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot–style order amend validation (LOCAL): change price and/or quantity of an open
 * LIMIT / LIMIT_MAKER resting order. Same {@code orderId} is kept. Same-price quantity decrease
 * uses matching keep-priority; other amends re-place (time priority may change).
 */
public final class AmendRules {

    private AmendRules() {}

    public record AmendPlan(
            BigDecimal newPrice,
            BigDecimal newOrigQty,
            BigDecimal leavesQty,
            boolean priceChanged,
            boolean qtyChanged,
            /** Same price + quantity decrease only → matching keep-priority path. */
            boolean keepPriority) {}

    public static AmendPlan plan(
            SymbolRules rules,
            String type,
            String tif,
            String status,
            BigDecimal currentPrice,
            BigDecimal currentOrigQty,
            BigDecimal executedQty,
            BigDecimal icebergQty,
            Long orderListId,
            BigDecimal requestedPrice,
            BigDecimal requestedQty,
            BigDecimal referencePrice) {
        if (orderListId != null) {
            throw new BusinessException(
                    "AMEND_NOT_ALLOWED",
                    "Amend is not supported for order-list legs; cancel the list or use cancelReplace",
                    HttpStatus.BAD_REQUEST);
        }
        if (icebergQty != null) {
            throw new BusinessException(
                    "AMEND_NOT_ALLOWED", "Amend is not supported for iceberg orders in LOCAL", HttpStatus.BAD_REQUEST);
        }
        String ot = type == null ? "" : type.trim().toUpperCase();
        if (!"LIMIT".equals(ot) && !"LIMIT_MAKER".equals(ot)) {
            throw new BusinessException(
                    "AMEND_NOT_ALLOWED",
                    "Amend only supported for LIMIT / LIMIT_MAKER in LOCAL",
                    HttpStatus.BAD_REQUEST);
        }
        String st = status == null ? "" : status.trim().toUpperCase();
        if (!"NEW".equals(st) && !"PARTIALLY_FILLED".equals(st)) {
            throw new BusinessException(
                    "ORDER_FINISHED", "Order cannot be amended from status " + status, HttpStatus.CONFLICT);
        }
        String tf = tif == null ? "" : tif.trim().toUpperCase();
        if (!"GTC".equals(tf) && !"GTD".equals(tf) && !"GTX".equals(tf)) {
            throw new BusinessException(
                    "AMEND_NOT_ALLOWED",
                    "Amend only supported for GTC/GTD/GTX resting orders",
                    HttpStatus.BAD_REQUEST);
        }
        if (requestedPrice == null && requestedQty == null) {
            throw new BusinessException(
                    "PARAM_EXCEPTION", "price and/or quantity required to amend", HttpStatus.BAD_REQUEST);
        }

        BigDecimal exec = executedQty == null ? BigDecimal.ZERO : executedQty;
        BigDecimal newPrice = requestedPrice != null ? requestedPrice : currentPrice;
        BigDecimal newOrig = requestedQty != null ? requestedQty : currentOrigQty;
        if (newPrice == null || newOrig == null) {
            throw new BusinessException("PARAM_EXCEPTION", "current price/qty missing", HttpStatus.BAD_REQUEST);
        }

        try {
            newPrice = PreTradeFilters.canonicalPrice(rules, newPrice);
            newOrig = PreTradeFilters.canonicalQty(rules, newOrig);
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    "FILTER_FAILURE", "price/qty scale incompatible with symbol rules", HttpStatus.BAD_REQUEST);
        }

        PreTradeFilters.validateLimit(rules, newPrice, newOrig, referencePrice);

        if (newOrig.compareTo(exec) < 0) {
            throw new BusinessException(
                    "PARAM_EXCEPTION",
                    "quantity cannot be less than executedQty",
                    HttpStatus.BAD_REQUEST);
        }
        BigDecimal leaves = newOrig.subtract(exec);
        if (leaves.signum() <= 0) {
            throw new BusinessException(
                    "PARAM_EXCEPTION",
                    "amended remaining quantity must be positive; cancel instead",
                    HttpStatus.BAD_REQUEST);
        }

        boolean priceChanged = currentPrice == null || newPrice.compareTo(currentPrice) != 0;
        boolean qtyChanged = currentOrigQty == null || newOrig.compareTo(currentOrigQty) != 0;
        if (!priceChanged && !qtyChanged) {
            throw new BusinessException(
                    "PARAM_EXCEPTION", "amend must change price and/or quantity", HttpStatus.BAD_REQUEST);
        }
        boolean keepPriority =
                !priceChanged
                        && qtyChanged
                        && currentOrigQty != null
                        && newOrig.compareTo(currentOrigQty) < 0;
        return new AmendPlan(newPrice, newOrig, leaves, priceChanged, qtyChanged, keepPriority);
    }

    /**
     * Binance Spot {@code PUT /api/v3/order/amend/keepPriority}: quantity decrease only; price
     * unchanged; matching time priority preserved.
     */
    public static AmendPlan planKeepPriority(
            SymbolRules rules,
            String type,
            String tif,
            String status,
            BigDecimal currentPrice,
            BigDecimal currentOrigQty,
            BigDecimal executedQty,
            BigDecimal icebergQty,
            Long orderListId,
            BigDecimal newQty,
            BigDecimal referencePrice) {
        if (newQty == null) {
            throw new BusinessException("PARAM_EXCEPTION", "newQty is required", HttpStatus.BAD_REQUEST);
        }
        AmendPlan plan = plan(
                rules,
                type,
                tif,
                status,
                currentPrice,
                currentOrigQty,
                executedQty,
                icebergQty,
                orderListId,
                null,
                newQty,
                referencePrice);
        if (!plan.keepPriority()) {
            throw new BusinessException(
                    "PARAM_EXCEPTION",
                    "newQty must be greater than 0 and less than the order quantity",
                    HttpStatus.BAD_REQUEST);
        }
        return plan;
    }
}
