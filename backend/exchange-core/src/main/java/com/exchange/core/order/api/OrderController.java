package com.exchange.core.order.api;

import com.exchange.core.clearing.TradeQueryService;
import com.exchange.core.clearing.TradeView;
import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.identity.apikey.ApiKeyAuthenticationFilter;
import com.exchange.core.identity.apikey.ClientIp;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.order.domain.CancelReplaceView;
import com.exchange.core.order.domain.NewOrderRespTypes;
import com.exchange.core.order.domain.OcoOrderListView;
import com.exchange.core.order.domain.OrderAmendmentView;
import com.exchange.core.order.domain.OrderView;
import com.exchange.core.order.service.MyFiltersService;
import com.exchange.core.order.service.OrderService;
import com.exchange.core.order.service.OrderService.AmendKeepPriorityCommand;
import com.exchange.core.order.service.OrderService.AmendKeepPriorityResult;
import com.exchange.core.order.service.OrderService.AmendOrderCommand;
import com.exchange.core.order.service.OrderService.CancelReplaceCommand;
import com.exchange.core.order.service.OrderService.PlaceOcoCommand;
import com.exchange.core.order.service.OrderService.PlaceOrderCommand;
import com.exchange.core.order.service.OrderService.PlaceOtoCommand;
import com.exchange.core.order.service.OrderService.PlaceOtocoCommand;
import com.exchange.core.order.service.SymbolCatalog;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OrderController {

    private final OrderService orderService;
    private final SymbolCatalog symbolCatalog;
    private final TradeQueryService tradeQueryService;
    private final JdbcTemplate jdbc;
    private final OrderCountLimitService orderCountLimitService;
    private final MyFiltersService myFiltersService;

    public OrderController(
            OrderService orderService,
            SymbolCatalog symbolCatalog,
            TradeQueryService tradeQueryService,
            JdbcTemplate jdbc,
            OrderCountLimitService orderCountLimitService,
            MyFiltersService myFiltersService) {
        this.orderService = orderService;
        this.symbolCatalog = symbolCatalog;
        this.tradeQueryService = tradeQueryService;
        this.jdbc = jdbc;
        this.orderCountLimitService = orderCountLimitService;
        this.myFiltersService = myFiltersService;
    }

    public record PlaceOrderRequest(
            @NotBlank String symbol,
            @NotBlank String side,
            @NotBlank String type,
            @JsonAlias("timeInForce") String tif,
            BigDecimal price,
            @JsonAlias("stopPrice") BigDecimal stopPrice,
            @JsonAlias("trailingDelta") Long trailingDelta,
            @JsonAlias("icebergQty") BigDecimal icebergQty,
            @JsonAlias("goodTillDate") Long goodTillDate,
            @DecimalMin("0.00000001") BigDecimal quantity,
            @JsonAlias("quoteOrderQty") BigDecimal quoteOrderQty,
            @NotBlank @Size(max = 64) String clientOrderId,
            @JsonAlias("selfTradePreventionMode") String selfTradePreventionMode,
            @JsonAlias("newOrderRespType") String newOrderRespType) {}

    public record AmendOrderRequest(
            @NotBlank String symbol,
            Long orderId,
            @JsonAlias("origClientOrderId") String origClientOrderId,
            BigDecimal price,
            @DecimalMin("0.00000001") BigDecimal quantity,
            @JsonAlias("newOrderRespType") String newOrderRespType) {}

    public record AmendKeepPriorityRequest(
            @NotBlank String symbol,
            Long orderId,
            @JsonAlias("origClientOrderId") String origClientOrderId,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("newQty") BigDecimal newQty,
            @JsonAlias("newClientOrderId") @Size(max = 64) String newClientOrderId) {}

    /**
     * Binance Spot–style order amend: {@code PUT /api/v3/order} — change price and/or quantity
     * while keeping the same {@code orderId}.
     */
    @PutMapping({"/order", "/orders"})
    public ApiResponse<Map<String, Object>> amend(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody AmendOrderRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        OrderView order = orderService.amend(new AmendOrderCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.orderId(),
                request.origClientOrderId(),
                request.price(),
                request.quantity()));
        String respType = NewOrderRespTypes.resolve(request.newOrderRespType(), order.type());
        List<TradeView> fills = List.of();
        if ("FULL".equals(respType)) {
            fills = tradeQueryService.listForOrder(accountId, order.orderId());
        }
        return ApiResponse.ok(
                NewOrderRespTypes.project(order, respType, fills), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code PUT /api/v3/order/amend/keepPriority}: same-price quantity decrease
     * keeping matching time priority.
     */
    @PutMapping({"/order/amend/keepPriority", "/orders/amend/keepPriority"})
    public ApiResponse<Map<String, Object>> amendKeepPriority(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AmendKeepPriorityRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        AmendKeepPriorityResult result = orderService.amendKeepPriority(new AmendKeepPriorityCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.orderId(),
                request.origClientOrderId(),
                request.newQty(),
                request.newClientOrderId()));
        OrderView o = result.amendedOrder();
        Map<String, Object> amended = new java.util.LinkedHashMap<>();
        amended.put("symbol", o.symbol());
        amended.put("orderId", o.orderId());
        amended.put("orderListId", o.orderListId());
        amended.put("origClientOrderId", result.origClientOrderId());
        amended.put("clientOrderId", o.clientOrderId());
        amended.put("price", o.price() == null ? null : o.price().toPlainString());
        amended.put("qty", o.origQty() == null ? null : o.origQty().toPlainString());
        amended.put("executedQty", o.executedQty() == null ? null : o.executedQty().toPlainString());
        amended.put("cummulativeQuoteQty", o.cumQuote() == null ? null : o.cumQuote().toPlainString());
        amended.put("status", o.status());
        amended.put("timeInForce", o.tif());
        amended.put("type", o.type());
        amended.put("side", o.side());
        amended.put(
                "workingTime",
                o.updatedAt() == null ? null : o.updatedAt().toInstant().toEpochMilli());
        amended.put("selfTradePreventionMode", "NONE");
        return ApiResponse.ok(
                Map.of(
                        "transactTime",
                        result.transactTime(),
                        "executionId",
                        result.executionId(),
                        "amendedOrder",
                        amended),
                UUID.randomUUID().toString());
    }

    /** Binance Spot {@code GET /api/v3/order/amendments}. */
    @GetMapping({"/order/amendments", "/orders/amendments"})
    public ApiResponse<List<OrderAmendmentView>> orderAmendments(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String symbol,
            @RequestParam long orderId,
            @RequestParam(required = false) Long fromExecutionId,
            @RequestParam(required = false) Integer limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.listAmendments(accountId, symbol, orderId, fromExecutionId, limit),
                UUID.randomUUID().toString());
    }

    @PostMapping({"/orders", "/order"})
    public ApiResponse<Map<String, Object>> place(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PlaceOrderRequest request,
            HttpServletResponse response) {
        UUID accountId = requireSpotAccount(principal.userId());
        OrderView order = orderService.place(new PlaceOrderCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.side(),
                request.type(),
                request.tif(),
                request.price(),
                request.stopPrice(),
                request.quantity(),
                request.quoteOrderQty(),
                request.clientOrderId(),
                null,
                request.selfTradePreventionMode(),
                request.trailingDelta(),
                request.icebergQty(),
                request.goodTillDate(),
                false));
        return respondNewOrder(accountId, order, request.newOrderRespType(), response);
    }

    /**
     * Binance Spot {@code POST /api/v3/sor/order}: smart order routing (LOCAL: single book,
     * {@code usedSor=true}, {@code workingFloor=EXCHANGE}).
     */
    @PostMapping({"/sor/order", "/sor/orders"})
    public ApiResponse<Map<String, Object>> placeSor(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PlaceOrderRequest request,
            HttpServletResponse response) {
        UUID accountId = requireSpotAccount(principal.userId());
        OrderView order = orderService.placeSor(new PlaceOrderCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.side(),
                request.type(),
                request.tif(),
                request.price(),
                request.stopPrice(),
                request.quantity(),
                request.quoteOrderQty(),
                request.clientOrderId(),
                null,
                request.selfTradePreventionMode(),
                request.trailingDelta(),
                request.icebergQty(),
                request.goodTillDate(),
                false));
        return respondNewOrder(accountId, order, request.newOrderRespType(), response);
    }

    private ApiResponse<Map<String, Object>> respondNewOrder(
            UUID accountId, OrderView order, String newOrderRespType, HttpServletResponse response) {
        OrderCountLimitService.Counts counts = orderCountLimitService.snapshot(accountId);
        response.setHeader(OrderCountLimitService.HDR_10S, String.valueOf(counts.count10s()));
        response.setHeader(OrderCountLimitService.HDR_1D, String.valueOf(counts.count1d()));
        String respType = NewOrderRespTypes.resolve(newOrderRespType, order.type());
        List<TradeView> fills = List.of();
        if ("FULL".equals(respType)) {
            fills = tradeQueryService.listForOrder(accountId, order.orderId());
        }
        return ApiResponse.ok(
                NewOrderRespTypes.project(order, respType, fills), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style order test: identical validation to place, no funds freeze / matching /
     * persistence. Success body is an empty object.
     */
    @PostMapping({"/order/test", "/orders/test"})
    public ApiResponse<Map<String, Object>> testPlace(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOrderRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.testPlace(new PlaceOrderCommand(
                        principal.userId(),
                        accountId,
                        request.symbol(),
                        request.side(),
                        request.type(),
                        request.tif(),
                        request.price(),
                        request.stopPrice(),
                        request.quantity(),
                        request.quoteOrderQty(),
                        request.clientOrderId(),
                        null,
                        request.selfTradePreventionMode(),
                        request.trailingDelta(),
                        request.icebergQty(),
                        request.goodTillDate(),
                        false)),
                UUID.randomUUID().toString());
    }

    /**
     * OCO body: legacy {@code price/stopPrice/stopLimitPrice} or Binance {@code above*}/{@code below*}
     * fields (prefer above/below when present).
     */
    public record PlaceOcoRequest(
            @NotBlank String symbol,
            @NotBlank String side,
            @NotNull @DecimalMin("0.00000001") BigDecimal quantity,
            @DecimalMin("0.00000001") BigDecimal price,
            @JsonAlias("stopPrice") @DecimalMin("0.00000001") BigDecimal stopPrice,
            @JsonAlias("stopLimitPrice") @DecimalMin("0.00000001") BigDecimal stopLimitPrice,
            @JsonAlias("stopLimitType") String stopLimitType,
            @NotBlank @Size(max = 64) @JsonAlias("listClientOrderId") String listClientOrderId,
            @Size(max = 64) @JsonAlias("limitClientOrderId") String limitClientOrderId,
            @Size(max = 64) @JsonAlias("stopClientOrderId") String stopClientOrderId,
            @JsonAlias("aboveType") String aboveType,
            @DecimalMin("0.00000001") @JsonAlias("abovePrice") BigDecimal abovePrice,
            @JsonAlias("aboveTimeInForce") String aboveTimeInForce,
            @Size(max = 64) @JsonAlias("aboveClientOrderId") String aboveClientOrderId,
            @JsonAlias("belowType") String belowType,
            @DecimalMin("0.00000001") @JsonAlias("belowPrice") BigDecimal belowPrice,
            @DecimalMin("0.00000001") @JsonAlias("belowStopPrice") BigDecimal belowStopPrice,
            @Size(max = 64) @JsonAlias("belowClientOrderId") String belowClientOrderId) {}

    /** Binance Spot–style OCO: above LIMIT/LIMIT_MAKER + below stop-limit. */
    @PostMapping({"/order/oco", "/orderList/oco"})
    public ApiResponse<OcoOrderListView> placeOco(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOcoRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        boolean modern = (request.aboveType() != null && !request.aboveType().isBlank())
                || (request.belowType() != null && !request.belowType().isBlank())
                || request.abovePrice() != null
                || request.belowPrice() != null
                || request.belowStopPrice() != null;
        BigDecimal abovePrice = modern && request.abovePrice() != null ? request.abovePrice() : request.price();
        BigDecimal belowStop = modern && request.belowStopPrice() != null ? request.belowStopPrice() : request.stopPrice();
        BigDecimal belowLimit = modern && request.belowPrice() != null ? request.belowPrice() : request.stopLimitPrice();
        String belowType = modern && request.belowType() != null && !request.belowType().isBlank()
                ? request.belowType()
                : request.stopLimitType();
        String aboveClient = request.aboveClientOrderId() != null
                ? request.aboveClientOrderId()
                : request.limitClientOrderId();
        String belowClient = request.belowClientOrderId() != null
                ? request.belowClientOrderId()
                : request.stopClientOrderId();
        OcoOrderListView list = orderService.placeOco(new PlaceOcoCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.side(),
                request.quantity(),
                abovePrice,
                belowStop,
                belowLimit,
                belowType,
                request.listClientOrderId(),
                aboveClient,
                belowClient,
                request.aboveType(),
                request.aboveTimeInForce()));
        return ApiResponse.ok(list, UUID.randomUUID().toString());
    }

    public record PlaceOtoRequest(
            @NotBlank String symbol,
            @NotBlank @Size(max = 64) @JsonAlias("listClientOrderId") String listClientOrderId,
            @NotBlank @JsonAlias("workingType") String workingType,
            @NotBlank @JsonAlias("workingSide") String workingSide,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingPrice") BigDecimal workingPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingQuantity") BigDecimal workingQuantity,
            @JsonAlias("workingTimeInForce") String workingTimeInForce,
            @Size(max = 64) @JsonAlias("workingClientOrderId") String workingClientOrderId,
            @NotBlank @JsonAlias("pendingType") String pendingType,
            @NotBlank @JsonAlias("pendingSide") String pendingSide,
            @DecimalMin("0.00000001") @JsonAlias("pendingPrice") BigDecimal pendingPrice,
            @JsonAlias("pendingStopPrice") BigDecimal pendingStopPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingQuantity") BigDecimal pendingQuantity,
            @JsonAlias("pendingTimeInForce") String pendingTimeInForce,
            @Size(max = 64) @JsonAlias("pendingClientOrderId") String pendingClientOrderId) {}

    /** Binance Spot–style OTO: working on book; pending activates after working fully fills. */
    @PostMapping({"/orderList/oto", "/order/oto"})
    public ApiResponse<OcoOrderListView> placeOto(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOtoRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        OcoOrderListView list = orderService.placeOto(new PlaceOtoCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.listClientOrderId(),
                request.workingType(),
                request.workingSide(),
                request.workingPrice(),
                request.workingQuantity(),
                request.workingTimeInForce(),
                request.workingClientOrderId(),
                request.pendingType(),
                request.pendingSide(),
                request.pendingPrice(),
                request.pendingStopPrice(),
                request.pendingQuantity(),
                request.pendingTimeInForce(),
                request.pendingClientOrderId()));
        return ApiResponse.ok(list, UUID.randomUUID().toString());
    }

    public record PlaceOpoRequest(
            @NotBlank String symbol,
            @NotBlank @Size(max = 64) @JsonAlias("listClientOrderId") String listClientOrderId,
            @NotBlank @JsonAlias("workingType") String workingType,
            @NotBlank @JsonAlias("workingSide") String workingSide,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingPrice") BigDecimal workingPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingQuantity") BigDecimal workingQuantity,
            @JsonAlias("workingTimeInForce") String workingTimeInForce,
            @Size(max = 64) @JsonAlias("workingClientOrderId") String workingClientOrderId,
            @NotBlank @JsonAlias("pendingType") String pendingType,
            @NotBlank @JsonAlias("pendingSide") String pendingSide,
            @DecimalMin("0.00000001") @JsonAlias("pendingPrice") BigDecimal pendingPrice,
            @JsonAlias("pendingStopPrice") BigDecimal pendingStopPrice,
            @JsonAlias("pendingTimeInForce") String pendingTimeInForce,
            @Size(max = 64) @JsonAlias("pendingClientOrderId") String pendingClientOrderId) {}

    /** Binance Spot OPO: working BUY funds pending SELL qty after full fill (no pendingQuantity). */
    @PostMapping({"/orderList/opo", "/order/opo"})
    public ApiResponse<OcoOrderListView> placeOpo(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOpoRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        OcoOrderListView list = orderService.placeOpo(new OrderService.PlaceOpoCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.listClientOrderId(),
                request.workingType(),
                request.workingSide(),
                request.workingPrice(),
                request.workingQuantity(),
                request.workingTimeInForce(),
                request.workingClientOrderId(),
                request.pendingType(),
                request.pendingSide(),
                request.pendingPrice(),
                request.pendingStopPrice(),
                request.pendingTimeInForce(),
                request.pendingClientOrderId()));
        return ApiResponse.ok(list, UUID.randomUUID().toString());
    }

    public record PlaceOtocoRequest(
            @NotBlank String symbol,
            @NotBlank @Size(max = 64) @JsonAlias("listClientOrderId") String listClientOrderId,
            @NotBlank @JsonAlias("workingType") String workingType,
            @NotBlank @JsonAlias("workingSide") String workingSide,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingPrice") BigDecimal workingPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingQuantity") BigDecimal workingQuantity,
            @JsonAlias("workingTimeInForce") String workingTimeInForce,
            @Size(max = 64) @JsonAlias("workingClientOrderId") String workingClientOrderId,
            @NotBlank @JsonAlias("pendingSide") String pendingSide,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingQuantity") BigDecimal pendingQuantity,
            @NotBlank @JsonAlias("pendingAboveType") String pendingAboveType,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingAbovePrice") BigDecimal pendingAbovePrice,
            @JsonAlias("pendingAboveTimeInForce") String pendingAboveTimeInForce,
            @Size(max = 64) @JsonAlias("pendingAboveClientOrderId") String pendingAboveClientOrderId,
            @JsonAlias("pendingBelowType") String pendingBelowType,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingBelowPrice") BigDecimal pendingBelowPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingBelowStopPrice") BigDecimal pendingBelowStopPrice,
            @Size(max = 64) @JsonAlias("pendingBelowClientOrderId") String pendingBelowClientOrderId) {}

    /** Binance Spot–style OTOCO: working fills then activates pendingAbove + pendingBelow as OCO. */
    @PostMapping({"/orderList/otoco", "/order/otoco"})
    public ApiResponse<OcoOrderListView> placeOtoco(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOtocoRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        OcoOrderListView list = orderService.placeOtoco(new PlaceOtocoCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.listClientOrderId(),
                request.workingType(),
                request.workingSide(),
                request.workingPrice(),
                request.workingQuantity(),
                request.workingTimeInForce(),
                request.workingClientOrderId(),
                request.pendingSide(),
                request.pendingQuantity(),
                request.pendingAboveType(),
                request.pendingAbovePrice(),
                request.pendingAboveTimeInForce(),
                request.pendingAboveClientOrderId(),
                request.pendingBelowType(),
                request.pendingBelowPrice(),
                request.pendingBelowStopPrice(),
                request.pendingBelowClientOrderId()));
        return ApiResponse.ok(list, UUID.randomUUID().toString());
    }

    public record PlaceOpocoRequest(
            @NotBlank String symbol,
            @NotBlank @Size(max = 64) @JsonAlias("listClientOrderId") String listClientOrderId,
            @NotBlank @JsonAlias("workingType") String workingType,
            @NotBlank @JsonAlias("workingSide") String workingSide,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingPrice") BigDecimal workingPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("workingQuantity") BigDecimal workingQuantity,
            @JsonAlias("workingTimeInForce") String workingTimeInForce,
            @Size(max = 64) @JsonAlias("workingClientOrderId") String workingClientOrderId,
            @NotBlank @JsonAlias("pendingSide") String pendingSide,
            @NotBlank @JsonAlias("pendingAboveType") String pendingAboveType,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingAbovePrice") BigDecimal pendingAbovePrice,
            @JsonAlias("pendingAboveTimeInForce") String pendingAboveTimeInForce,
            @Size(max = 64) @JsonAlias("pendingAboveClientOrderId") String pendingAboveClientOrderId,
            @JsonAlias("pendingBelowType") String pendingBelowType,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingBelowPrice") BigDecimal pendingBelowPrice,
            @NotNull @DecimalMin("0.00000001") @JsonAlias("pendingBelowStopPrice") BigDecimal pendingBelowStopPrice,
            @Size(max = 64) @JsonAlias("pendingBelowClientOrderId") String pendingBelowClientOrderId) {}

    /** Binance Spot OPOCO: OTOCO without pendingQuantity; pendings sized from working BUY fills. */
    @PostMapping({"/orderList/opoco", "/order/opoco"})
    public ApiResponse<OcoOrderListView> placeOpoco(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOpocoRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        OcoOrderListView list = orderService.placeOpoco(new OrderService.PlaceOpocoCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.listClientOrderId(),
                request.workingType(),
                request.workingSide(),
                request.workingPrice(),
                request.workingQuantity(),
                request.workingTimeInForce(),
                request.workingClientOrderId(),
                request.pendingSide(),
                request.pendingAboveType(),
                request.pendingAbovePrice(),
                request.pendingAboveTimeInForce(),
                request.pendingAboveClientOrderId(),
                request.pendingBelowType(),
                request.pendingBelowPrice(),
                request.pendingBelowStopPrice(),
                request.pendingBelowClientOrderId()));
        return ApiResponse.ok(list, UUID.randomUUID().toString());
    }

    @GetMapping({"/orderList/{listId}", "/orderLists/{listId}"})
    public ApiResponse<OcoOrderListView> getOrderList(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("listId") long listId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.getOrderList(accountId, listId), UUID.randomUUID().toString());
    }

    /** Binance Spot–style query order list by orderListId and/or origClientOrderId. */
    @GetMapping({"/orderList", "/orderLists"})
    public ApiResponse<OcoOrderListView> queryOrderList(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long orderListId,
            @RequestParam(required = false) String origClientOrderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.queryOrderList(accountId, orderListId, origClientOrderId),
                UUID.randomUUID().toString());
    }

    /** Binance Spot–style open order lists (EXECUTING). */
    @GetMapping({"/openOrderList", "/openOrderLists"})
    public ApiResponse<List<OcoOrderListView>> openOrderLists(
            @AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.openOrderLists(accountId), UUID.randomUUID().toString());
    }

    /** Binance Spot–style all order lists (optional fromId / startTime / endTime / limit). */
    @GetMapping({"/allOrderList", "/allOrderLists"})
    public ApiResponse<List<OcoOrderListView>> allOrderLists(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long fromId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(defaultValue = "500") int limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.allOrderLists(accountId, fromId, startTime, endTime, limit),
                UUID.randomUUID().toString());
    }

    @DeleteMapping({"/orderList/{listId}", "/orderLists/{listId}"})
    public ApiResponse<OcoOrderListView> cancelOrderList(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("listId") long listId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.cancelOrderList(principal.userId(), accountId, listId), UUID.randomUUID().toString());
    }

    /** Binance Spot–style cancel order list by orderListId and/or listClientOrderId. */
    @DeleteMapping({"/orderList", "/orderLists"})
    public ApiResponse<OcoOrderListView> cancelOrderListByQuery(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long orderListId,
            @RequestParam(required = false) String listClientOrderId,
            @RequestParam(required = false) String origClientOrderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        String clientId = listClientOrderId != null && !listClientOrderId.isBlank()
                ? listClientOrderId
                : origClientOrderId;
        return ApiResponse.ok(
                orderService.cancelOrderListByQuery(principal.userId(), accountId, orderListId, clientId),
                UUID.randomUUID().toString());
    }

    public record CancelReplaceRequest(
            Long cancelOrderId,
            @JsonAlias("cancelOrigClientOrderId") String cancelClientOrderId,
            @JsonAlias("cancelReplaceMode") String cancelReplaceMode,
            @NotBlank String symbol,
            @NotBlank String side,
            @NotBlank String type,
            @JsonAlias("timeInForce") String tif,
            BigDecimal price,
            @JsonAlias("stopPrice") BigDecimal stopPrice,
            @DecimalMin("0.00000001") BigDecimal quantity,
            @JsonAlias("quoteOrderQty") BigDecimal quoteOrderQty,
            @NotBlank @Size(max = 64) String clientOrderId) {}

    /** Binance Spot–style cancel an open order then place a new one. */
    @PostMapping({"/order/cancelReplace", "/orders/cancelReplace"})
    public ApiResponse<CancelReplaceView> cancelReplace(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody CancelReplaceRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        CancelReplaceView view = orderService.cancelReplace(new CancelReplaceCommand(
                principal.userId(),
                accountId,
                request.cancelOrderId(),
                request.cancelClientOrderId(),
                request.cancelReplaceMode(),
                request.symbol(),
                request.side(),
                request.type(),
                request.tif(),
                request.price(),
                request.stopPrice(),
                request.quantity(),
                request.quoteOrderQty(),
                request.clientOrderId()));
        return ApiResponse.ok(view, UUID.randomUUID().toString());
    }

    @DeleteMapping({"/orders/{orderId}", "/order/{orderId}"})
    public ApiResponse<OrderView> cancel(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("orderId") long orderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.cancel(principal.userId(), accountId, orderId), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style cancel: {@code DELETE /order?symbol=&orderId=} or
     * {@code origClientOrderId}. Declared separately from {@code /order/{orderId}}.
     */
    @DeleteMapping("/order")
    public ApiResponse<OrderView> cancelByQuery(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String symbol,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) String origClientOrderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.cancelByQuery(
                        principal.userId(), accountId, symbol, orderId, origClientOrderId),
                UUID.randomUUID().toString());
    }

    /** Cancel open orders (optional symbol / side / type). */
    @DeleteMapping({"/openOrders", "/orders/open"})
    public ApiResponse<List<OrderView>> cancelOpenOrders(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String side,
            @RequestParam(required = false) String type) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.cancelOpenOrders(principal.userId(), accountId, symbol, side, type),
                UUID.randomUUID().toString());
    }

    /** List open orders (optional symbol / side / type). */
    @GetMapping({"/orders/open", "/openOrders"})
    public ApiResponse<List<OrderView>> openOrders(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String side,
            @RequestParam(required = false) String type) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.listOpen(accountId, symbol, side, type), UUID.randomUUID().toString());
    }

    /** Binance Spot–style allOrders (optional symbol / orderId / startTime / endTime). */
    @GetMapping({"/orders", "/allOrders"})
    public ApiResponse<List<OrderView>> history(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(defaultValue = "500") int limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.listHistory(accountId, symbol, orderId, startTime, endTime, limit),
                UUID.randomUUID().toString());
    }

    @GetMapping("/orders/{orderId}")
    public ApiResponse<OrderView> get(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("orderId") long orderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.get(accountId, orderId), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style query order: {@code symbol} + {@code orderId} and/or
     * {@code origClientOrderId}.
     */
    @GetMapping("/order")
    public ApiResponse<OrderView> query(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String symbol,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) String origClientOrderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(
                orderService.query(accountId, symbol, orderId, origClientOrderId),
                UUID.randomUUID().toString());
    }

    @GetMapping("/markets")
    public ApiResponse<List<Map<String, Object>>> markets() {
        return ApiResponse.ok(symbolCatalog.markets(), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style exchangeInfo: filters + Spot capability flags; optional {@code symbol} or
     * {@code symbols}.
     */
    @GetMapping("/exchangeInfo")
    public ApiResponse<Map<String, Object>> exchangeInfo(
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String symbols) {
        return ApiResponse.ok(symbolCatalog.exchangeInfo(symbol, symbols), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot {@code GET /api/v3/myFilters}: account-relevant filters for a symbol
     * (includes account {@code MAX_ASSET} not shown on exchangeInfo).
     */
    @GetMapping("/myFilters")
    public ApiResponse<Map<String, Object>> myFilters(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String symbol,
            HttpServletRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        String apiKey = request.getHeader(ApiKeyAuthenticationFilter.HDR_API_KEY);
        String bucket = (apiKey != null && !apiKey.isBlank())
                ? "ak:" + apiKey.trim()
                : "ip:" + ClientIp.from(request);
        return ApiResponse.ok(
                myFiltersService.myFilters(accountId, symbol, bucket), UUID.randomUUID().toString());
    }

    /** LOCAL ops: upsert account MAX_ASSET for smoke / risk experiments. */
    @PostMapping("/account/maxAsset")
    public ApiResponse<Map<String, Object>> upsertMaxAsset(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody MaxAssetRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        myFiltersService.upsertMaxAsset(accountId, request.asset(), request.limit());
        return ApiResponse.ok(
                Map.of(
                        "asset", request.asset().trim().toUpperCase(),
                        "limit", request.limit().stripTrailingZeros().toPlainString()),
                UUID.randomUUID().toString());
    }

    public record MaxAssetRequest(
            @NotBlank String asset, @NotNull @DecimalMin("0.00000001") BigDecimal limit) {}

    private UUID requireSpotAccount(UUID userId) {
        UUID accountId = jdbc.query(
                "SELECT id FROM accounts WHERE user_id=? AND account_type='SPOT' AND mode='LOCAL' AND status='ACTIVE'",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (accountId == null) {
            throw new BusinessException("ACCOUNT_MISSING", "Spot account missing", HttpStatus.NOT_FOUND);
        }
        return accountId;
    }
}
