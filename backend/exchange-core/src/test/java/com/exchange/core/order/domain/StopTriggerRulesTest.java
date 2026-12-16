package com.exchange.core.order.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class StopTriggerRulesTest {

    @Test
    void stopLossSellTriggersOnDrop() {
        assertTrue(StopTriggerRules.shouldTrigger(
                "STOP_LOSS_LIMIT", "SELL", new BigDecimal("100"), new BigDecimal("99")));
        assertFalse(StopTriggerRules.shouldTrigger(
                "STOP_LOSS_LIMIT", "SELL", new BigDecimal("100"), new BigDecimal("101")));
    }

    @Test
    void takeProfitSellTriggersOnRise() {
        assertTrue(StopTriggerRules.shouldTrigger(
                "TAKE_PROFIT_LIMIT", "SELL", new BigDecimal("100"), new BigDecimal("101")));
        assertFalse(StopTriggerRules.shouldTrigger(
                "TAKE_PROFIT_LIMIT", "SELL", new BigDecimal("100"), new BigDecimal("99")));
    }

    @Test
    void stopLossBuyTriggersOnRise() {
        assertTrue(StopTriggerRules.shouldTrigger(
                "STOP_LOSS_LIMIT", "BUY", new BigDecimal("100"), new BigDecimal("101")));
    }

    @Test
    void takeProfitBuyTriggersOnDrop() {
        assertTrue(StopTriggerRules.shouldTrigger(
                "TAKE_PROFIT_LIMIT", "BUY", new BigDecimal("100"), new BigDecimal("99")));
    }

    @Test
    void stopLossMarketUsesSameBandAsLimit() {
        assertTrue(StopTriggerRules.isStopMarketType("STOP_LOSS"));
        assertTrue(StopTriggerRules.shouldTrigger(
                "STOP_LOSS", "SELL", new BigDecimal("100"), new BigDecimal("99")));
        assertFalse(StopTriggerRules.shouldTrigger(
                "STOP_LOSS", "SELL", new BigDecimal("100"), new BigDecimal("101")));
    }

    @Test
    void takeProfitMarketUsesSameBandAsLimit() {
        assertTrue(StopTriggerRules.shouldTrigger(
                "TAKE_PROFIT", "SELL", new BigDecimal("100"), new BigDecimal("101")));
        assertFalse(StopTriggerRules.shouldTrigger(
                "TAKE_PROFIT", "SELL", new BigDecimal("100"), new BigDecimal("99")));
    }
}
