package com.exchange.core.userdata;

import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.order.domain.OrderView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Best-effort Binance-style private event publisher (never fails OMS/clearing). */
@Component
public class UserDataPublisher {

    private static final Logger log = LoggerFactory.getLogger(UserDataPublisher.class);

    private final UserDataWsHub hub;
    private final LedgerService ledgerService;

    public UserDataPublisher(UserDataWsHub hub, LedgerService ledgerService) {
        this.hub = hub;
        this.ledgerService = ledgerService;
    }

    public void publishExecutionReport(OrderView order, String executionType, BigDecimal lastQty, BigDecimal lastPrice) {
        if (order == null || order.accountId() == null || !hub.hasSubscribers(order.accountId())) {
            return;
        }
        try {
            long now = Instant.now().toEpochMilli();
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("e", "executionReport");
            event.put("E", now);
            event.put("s", order.symbol());
            event.put("c", order.clientOrderId());
            event.put("S", order.side());
            event.put("o", order.type());
            event.put("f", order.tif());
            event.put("q", str(order.origQty()));
            event.put("p", order.price() == null ? "0" : str(order.price()));
            event.put("x", executionType);
            event.put("X", order.status());
            event.put("i", order.orderId());
            event.put("l", str(lastQty == null ? BigDecimal.ZERO : lastQty));
            event.put("L", str(lastPrice == null ? BigDecimal.ZERO : lastPrice));
            event.put("z", str(order.executedQty()));
            event.put("Z", str(order.cumQuote() == null ? BigDecimal.ZERO : order.cumQuote()));
            event.put("T", now);
            hub.publish(order.accountId(), event);
        } catch (Exception ex) {
            log.warn("publishExecutionReport failed orderId={}", order.orderId(), ex);
        }
    }

    public void publishAccountPosition(UUID accountId) {
        if (accountId == null || !hub.hasSubscribers(accountId)) {
            return;
        }
        try {
            List<BalanceView> balances = ledgerService.listBalances(accountId);
            List<Map<String, Object>> rows = new ArrayList<>();
            for (BalanceView b : balances) {
                rows.add(Map.of(
                        "a", b.assetCode(),
                        "f", str(b.available()),
                        "l", str(b.frozen())));
            }
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("e", "outboundAccountPosition");
            event.put("E", Instant.now().toEpochMilli());
            event.put("B", rows);
            hub.publish(accountId, event);
        } catch (Exception ex) {
            log.warn("publishAccountPosition failed accountId={}", accountId, ex);
        }
    }

    private static String str(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }
}
