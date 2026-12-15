package com.exchange.core.common.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "exchange.rate-limit")
public class RateLimitProperties {

    /** Master switch. */
    private boolean enabled = true;

    /** Max request weight per minute per bucket (IP or API key). */
    private int requestsPerMinute = 600;

    /** Weight for POST/PUT/DELETE /api/v1/order(s). */
    private int orderWeight = 5;

    /** Default weight for other API calls. */
    private int defaultWeight = 1;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getRequestsPerMinute() {
        return requestsPerMinute;
    }

    public void setRequestsPerMinute(int requestsPerMinute) {
        this.requestsPerMinute = requestsPerMinute;
    }

    public int getOrderWeight() {
        return orderWeight;
    }

    public void setOrderWeight(int orderWeight) {
        this.orderWeight = orderWeight;
    }

    public int getDefaultWeight() {
        return defaultWeight;
    }

    public void setDefaultWeight(int defaultWeight) {
        this.defaultWeight = defaultWeight;
    }
}
