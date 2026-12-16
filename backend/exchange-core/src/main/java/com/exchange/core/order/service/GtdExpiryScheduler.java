package com.exchange.core.order.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Polls due GTD orders and expires them (matching cancel + EXPIRED + release). */
@Component
public class GtdExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(GtdExpiryScheduler.class);

    private final OrderService orderService;
    private final boolean enabled;

    public GtdExpiryScheduler(
            OrderService orderService,
            @Value("${exchange.gtd.expiry-enabled:true}") boolean enabled) {
        this.orderService = orderService;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${exchange.gtd.poll-ms:1000}")
    public void poll() {
        if (!enabled) {
            return;
        }
        int n = orderService.expireDueGtdOrders();
        if (n > 0) {
            log.info("Expired {} GTD order(s)", n);
        }
    }
}
