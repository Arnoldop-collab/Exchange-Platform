package com.exchange.binance;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BinanceTestnetAdapter implements ExchangeAdapter {

    @Value("${binance.testnet.enabled:false}")
    private boolean enabled;

    @Override
    public String name() {
        return "BINANCE_SPOT_TESTNET";
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
