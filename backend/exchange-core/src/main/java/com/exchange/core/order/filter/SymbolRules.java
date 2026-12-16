package com.exchange.core.order.filter;

import java.math.BigDecimal;

/** Trading-pair rules used for pre-trade filters (Binance Spot filter semantics). */
public record SymbolRules(
        String symbol,
        String baseAsset,
        String quoteAsset,
        int priceScale,
        int qtyScale,
        BigDecimal priceTick,
        BigDecimal qtyStep,
        BigDecimal minQty,
        BigDecimal minNotional,
        String status,
        int makerFeeBps,
        int takerFeeBps,
        BigDecimal percentMultiplierUp,
        BigDecimal percentMultiplierDown,
        int maxNumOrders,
        int maxNumAlgoOrders,
        /** Binance PERCENT_PRICE.avgPriceMins; 0 = use book/last as reference. */
        int avgPriceMins) {}
