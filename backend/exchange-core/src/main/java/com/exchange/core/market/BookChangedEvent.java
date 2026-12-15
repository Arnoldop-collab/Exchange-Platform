package com.exchange.core.market;

/** Fired when the matching book may have changed (resting place / cancel / expire). */
public record BookChangedEvent(String symbol) {}
