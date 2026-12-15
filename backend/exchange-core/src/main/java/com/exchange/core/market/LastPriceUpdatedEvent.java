package com.exchange.core.market;

import java.math.BigDecimal;

/** Fired after a LOCAL last price observation (trade settlement / ticker upsert). */
public record LastPriceUpdatedEvent(String symbol, BigDecimal lastPrice) {}
