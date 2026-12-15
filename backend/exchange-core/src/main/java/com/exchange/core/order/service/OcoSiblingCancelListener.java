package com.exchange.core.order.service;

import com.exchange.core.order.domain.OrderTerminalEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Cancels the other OCO leg after a listed order reaches a terminal status. */
@Component
public class OcoSiblingCancelListener {

    private static final Logger log = LoggerFactory.getLogger(OcoSiblingCancelListener.class);

    private final OrderService orderService;

    public OcoSiblingCancelListener(OrderService orderService) {
        this.orderService = orderService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTerminal(OrderTerminalEvent event) {
        if (event == null || event.orderListId() == null) {
            return;
        }
        try {
            orderService.onOrderTerminal(event);
        } catch (Exception ex) {
            log.warn(
                    "OCO sibling cancel failed orderId={} listId={} status={}",
                    event.orderId(),
                    event.orderListId(),
                    event.status(),
                    ex);
        }
    }
}
