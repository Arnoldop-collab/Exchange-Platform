package com.exchange.core.order.domain;

import com.exchange.core.clearing.TradeView;
import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Binance Spot {@code newOrderRespType}: ACK / RESULT / FULL projection from {@link OrderView}.
 */
public final class NewOrderRespTypes {

    private NewOrderRespTypes() {}

    /**
     * Defaults: {@code LIMIT}/{@code MARKET} → FULL; all other types → ACK when unset.
     */
    public static String resolve(String requested, String orderType) {
        if (requested != null && !requested.isBlank()) {
            String t = requested.trim().toUpperCase(Locale.ROOT);
            if (!"ACK".equals(t) && !"RESULT".equals(t) && !"FULL".equals(t)) {
                throw new BusinessException(
                        "INVALID_RESP_TYPE",
                        "newOrderRespType must be ACK, RESULT, or FULL",
                        HttpStatus.BAD_REQUEST);
            }
            return t;
        }
        String ot = orderType == null ? "" : orderType.trim().toUpperCase(Locale.ROOT);
        if ("LIMIT".equals(ot) || "MARKET".equals(ot)) {
            return "FULL";
        }
        return "ACK";
    }

    public static Map<String, Object> project(OrderView order, String respType, List<TradeView> fills) {
        String type = resolve(respType, order.type());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("symbol", order.symbol());
        out.put("orderId", order.orderId());
        out.put("orderListId", order.orderListId());
        out.put("clientOrderId", order.clientOrderId());
        out.put("transactTime", order.transactTime());
        if ("ACK".equals(type)) {
            return out;
        }
        out.put("price", plain(order.price()));
        out.put("origQty", plain(order.origQty()));
        out.put("executedQty", plain(order.executedQty()));
        out.put("cummulativeQuoteQty", plain(order.cummulativeQuoteQty()));
        out.put("status", order.status());
        out.put("timeInForce", order.timeInForce());
        out.put("type", order.type());
        out.put("side", order.side());
        if (order.stopPrice() != null) {
            out.put("stopPrice", plain(order.stopPrice()));
        }
        if (order.trailingDelta() != null) {
            out.put("trailingDelta", order.trailingDelta());
        }
        if (order.icebergQty() != null) {
            out.put("icebergQty", plain(order.icebergQty()));
        }
        if (order.goodTillDate() != null) {
            out.put("goodTillDate", order.goodTillDate());
        }
        if (order.preventedQty() != null && order.preventedQty().signum() > 0) {
            out.put("preventedQuantity", plain(order.preventedQty()));
        }
        Long working = order.updateTime() != null ? order.updateTime() : order.transactTime();
        out.put("workingTime", working);
        out.put("selfTradePreventionMode", "NONE");
        if (Boolean.TRUE.equals(order.usedSor())) {
            out.put("usedSor", true);
            out.put("workingFloor", order.workingFloor() == null ? "EXCHANGE" : order.workingFloor());
        }
        if ("RESULT".equals(type)) {
            return out;
        }
        List<Map<String, Object>> fillRows = new ArrayList<>();
        if (fills != null) {
            for (TradeView t : fills) {
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("price", plain(t.price()));
                f.put("qty", plain(t.qty()));
                f.put("commission", plain(t.commission()));
                f.put("commissionAsset", t.commissionAsset());
                f.put("tradeId", t.id());
                fillRows.add(f);
            }
        }
        out.put("fills", fillRows);
        return out;
    }

    private static String plain(BigDecimal v) {
        if (v == null) {
            return "0";
        }
        return v.stripTrailingZeros().toPlainString();
    }
}
