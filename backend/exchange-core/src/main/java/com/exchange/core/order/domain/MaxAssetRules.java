package com.exchange.core.order.domain;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot {@code MAX_ASSET}: max base qty or quote notional per single order for an account.
 */
public final class MaxAssetRules {

    private MaxAssetRules() {}

    /**
     * @param limits map assetCode → max quantity/notional for a single order
     */
    public static void validate(
            SymbolRules rules,
            String side,
            BigDecimal price,
            BigDecimal quantity,
            Map<String, BigDecimal> limits) {
        validate(rules, side, price, quantity, null, limits);
    }

    /**
     * @param quoteOrderQty optional MARKET quote size; checked against quote-asset MAX_ASSET
     * @param limits map assetCode → max quantity/notional for a single order
     */
    public static void validate(
            SymbolRules rules,
            String side,
            BigDecimal price,
            BigDecimal quantity,
            BigDecimal quoteOrderQty,
            Map<String, BigDecimal> limits) {
        if (limits == null || limits.isEmpty() || rules == null) {
            return;
        }
        BigDecimal baseLimit = limits.get(rules.baseAsset());
        if (baseLimit != null && quantity != null && quantity.signum() > 0 && quantity.compareTo(baseLimit) > 0) {
            throw new BusinessException(
                    "MAX_ASSET",
                    "quantity exceeds MAX_ASSET for " + rules.baseAsset() + " limit=" + baseLimit.toPlainString(),
                    HttpStatus.BAD_REQUEST);
        }
        BigDecimal quoteLimit = limits.get(rules.quoteAsset());
        if (quoteLimit == null) {
            return;
        }
        if (quoteOrderQty != null && quoteOrderQty.signum() > 0 && quoteOrderQty.compareTo(quoteLimit) > 0) {
            throw new BusinessException(
                    "MAX_ASSET",
                    "quoteOrderQty exceeds MAX_ASSET for "
                            + rules.quoteAsset()
                            + " limit="
                            + quoteLimit.toPlainString(),
                    HttpStatus.BAD_REQUEST);
        }
        if (price != null && price.signum() > 0 && quantity != null && quantity.signum() > 0) {
            BigDecimal notional = price.multiply(quantity);
            if (notional.compareTo(quoteLimit) > 0) {
                throw new BusinessException(
                        "MAX_ASSET",
                        "notional exceeds MAX_ASSET for "
                                + rules.quoteAsset()
                                + " limit="
                                + quoteLimit.toPlainString(),
                        HttpStatus.BAD_REQUEST);
            }
        }
    }

    public static List<Map<String, Object>> toAssetFilterMaps(Map<String, BigDecimal> limits) {
        if (limits == null || limits.isEmpty()) {
            return List.of();
        }
        return limits.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(
                        e -> Map.<String, Object>of(
                                "filterType",
                                "MAX_ASSET",
                                "asset",
                                e.getKey(),
                                "limit",
                                e.getValue().stripTrailingZeros().toPlainString()))
                .toList();
    }
}
