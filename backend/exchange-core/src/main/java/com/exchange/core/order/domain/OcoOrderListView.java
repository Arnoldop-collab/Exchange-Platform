package com.exchange.core.order.domain;

import java.util.List;

public record OcoOrderListView(
        long orderListId,
        String listClientOrderId,
        String symbol,
        String contingencyType,
        String listStatus,
        List<OrderView> orders) {}
