package com.exchange.core.order.filter;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.http.HttpStatus;

/**
 * Binance-style pre-trade filters executed before ledger reserve.
 *
 * <p>Order: PRICE_FILTER → PERCENT_PRICE → LOT_SIZE → MIN_NOTIONAL. Illegal tick/step is rejected;
 * never silently rounded to pass.
 */
public final class PreTradeFilters {

    private PreTradeFilters() {}

    public static void validateLimit(SymbolRules rules, BigDecimal price, BigDecimal quantity) {
        validateLimit(rules, price, quantity, null);
    }

    public static void validateLimit(
            SymbolRules rules, BigDecimal price, BigDecimal quantity, BigDecimal referencePrice) {
        if (price == null) {
            throw new BusinessException("PRICE_REQUIRED", "LIMIT order requires price", HttpStatus.BAD_REQUEST);
        }
        if (quantity == null) {
            throw new BusinessException("INVALID_AMOUNT", "quantity is required", HttpStatus.BAD_REQUEST);
        }
        if (price.signum() <= 0 || quantity.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "price/qty must be positive", HttpStatus.BAD_REQUEST);
        }

        applyPriceFilter(rules, price);
        applyPercentPriceFilter(rules, price, referencePrice);
        applyLotSizeFilter(rules, quantity);
        applyMinNotionalFilter(rules, price, quantity);
    }

    /** MARKET: LOT_SIZE + MIN_NOTIONAL using reference price (best opposite / last). */
    public static void validateMarket(SymbolRules rules, BigDecimal quantity, BigDecimal referencePrice) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "quantity must be positive", HttpStatus.BAD_REQUEST);
        }
        if (referencePrice == null || referencePrice.signum() <= 0) {
            throw new BusinessException(
                    "NO_LIQUIDITY", "MARKET requires book/ticker reference price", HttpStatus.BAD_REQUEST);
        }
        applyLotSizeFilter(rules, quantity);
        applyMinNotionalFilter(rules, referencePrice, quantity);
    }

    /** Canonical amounts for persistence after filters pass (no rounding drift). */
    public static BigDecimal canonicalPrice(SymbolRules rules, BigDecimal price) {
        return price.stripTrailingZeros().setScale(rules.priceScale(), RoundingMode.UNNECESSARY);
    }

    public static BigDecimal canonicalQty(SymbolRules rules, BigDecimal quantity) {
        return quantity.stripTrailingZeros().setScale(rules.qtyScale(), RoundingMode.UNNECESSARY);
    }

    static void applyPriceFilter(SymbolRules rules, BigDecimal price) {
        BigDecimal tick = rules.priceTick();
        if (tick == null || tick.signum() <= 0) {
            throw new BusinessException("PRICE_FILTER", "price tick is not configured", HttpStatus.BAD_REQUEST);
        }
        if (price.compareTo(tick) < 0) {
            throw new BusinessException(
                    "PRICE_FILTER",
                    "price below minPrice (tickSize=" + tick.toPlainString() + ")",
                    HttpStatus.BAD_REQUEST);
        }
        if (!isMultipleOf(price, tick)) {
            throw new BusinessException(
                    "PRICE_FILTER",
                    "price not multiple of tickSize=" + tick.toPlainString(),
                    HttpStatus.BAD_REQUEST);
        }
    }

    static void applyLotSizeFilter(SymbolRules rules, BigDecimal quantity) {
        BigDecimal step = rules.qtyStep();
        if (step == null || step.signum() <= 0) {
            throw new BusinessException("LOT_SIZE", "qty step is not configured", HttpStatus.BAD_REQUEST);
        }
        if (quantity.compareTo(rules.minQty()) < 0) {
            throw new BusinessException(
                    "LOT_SIZE",
                    "quantity below minQty=" + rules.minQty().toPlainString(),
                    HttpStatus.BAD_REQUEST);
        }
        if (!isMultipleOf(quantity, step)) {
            throw new BusinessException(
                    "LOT_SIZE",
                    "quantity not multiple of stepSize=" + step.toPlainString(),
                    HttpStatus.BAD_REQUEST);
        }
    }

    static void applyMinNotionalFilter(SymbolRules rules, BigDecimal price, BigDecimal quantity) {
        BigDecimal notional = price.multiply(quantity);
        if (notional.compareTo(rules.minNotional()) < 0) {
            throw new BusinessException(
                    "MIN_NOTIONAL",
                    "notional below minNotional=" + rules.minNotional().toPlainString(),
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Binance Spot PERCENT_PRICE: {@code ref * multiplierDown <= price <= ref * multiplierUp}.
     * Skipped when reference price is unavailable (bootstrap / empty book).
     */
    static void applyPercentPriceFilter(SymbolRules rules, BigDecimal price, BigDecimal referencePrice) {
        if (referencePrice == null || referencePrice.signum() <= 0) {
            return;
        }
        BigDecimal up = rules.percentMultiplierUp();
        BigDecimal down = rules.percentMultiplierDown();
        if (up == null || down == null || up.signum() <= 0 || down.signum() <= 0) {
            return;
        }
        BigDecimal max = referencePrice.multiply(up);
        BigDecimal min = referencePrice.multiply(down);
        if (price.compareTo(max) > 0 || price.compareTo(min) < 0) {
            throw new BusinessException(
                    "PERCENT_PRICE",
                    "price outside percent band vs ref="
                            + referencePrice.toPlainString()
                            + " (down="
                            + down.toPlainString()
                            + ", up="
                            + up.toPlainString()
                            + ")",
                    HttpStatus.BAD_REQUEST);
        }
    }

    static boolean isMultipleOf(BigDecimal value, BigDecimal increment) {
        // Compare remainder to zero without float; tolerate trailing scale differences.
        BigDecimal rem = value.remainder(increment);
        return rem.compareTo(BigDecimal.ZERO) == 0;
    }
}
