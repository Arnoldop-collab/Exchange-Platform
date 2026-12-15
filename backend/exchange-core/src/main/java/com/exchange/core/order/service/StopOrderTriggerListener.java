package com.exchange.core.order.service;

import com.exchange.core.market.LastPriceUpdatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Activates stop-limit orders after last price is committed. */
@Component
public class StopOrderTriggerListener {

    private static final Logger log = LoggerFactory.getLogger(StopOrderTriggerListener.class);

    private final OrderService orderService;

    public StopOrderTriggerListener(OrderService orderService) {
        this.orderService = orderService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onLastPrice(LastPriceUpdatedEvent event) {
        try {
            int n = orderService.activateStops(event.symbol(), event.lastPrice());
            if (n > 0) {
                log.info("Activated {} stop order(s) for {} @ {}", n, event.symbol(), event.lastPrice());
            }
        } catch (Exception ex) {
            log.warn("Stop activation failed symbol={} price={}", event.symbol(), event.lastPrice(), ex);
        }
    }
}
