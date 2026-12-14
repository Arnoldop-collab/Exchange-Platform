package com.exchange.binance;

/**
 * Boundary for external exchange connectivity.
 * LOCAL matching engine must never be confused with this adapter.
 */
public interface ExchangeAdapter {

    String name();

    boolean isEnabled();
}
