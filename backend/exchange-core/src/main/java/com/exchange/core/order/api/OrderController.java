package com.exchange.core.order.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.order.domain.OrderView;
import com.exchange.core.order.service.OrderService;
import com.exchange.core.order.service.OrderService.PlaceOrderCommand;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OrderController {

    private final OrderService orderService;
    private final JdbcTemplate jdbc;

    public OrderController(OrderService orderService, JdbcTemplate jdbc) {
        this.orderService = orderService;
        this.jdbc = jdbc;
    }

    public record PlaceOrderRequest(
            @NotBlank String symbol,
            @NotBlank String side,
            @NotBlank String type,
            @JsonAlias("timeInForce") String tif,
            BigDecimal price,
            @NotNull @DecimalMin("0.00000001") BigDecimal quantity,
            @NotBlank @Size(max = 64) String clientOrderId) {}

    @PostMapping({"/orders", "/order"})
    public ApiResponse<OrderView> place(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody PlaceOrderRequest request) {
        UUID accountId = requireSpotAccount(principal.userId());
        OrderView order = orderService.place(new PlaceOrderCommand(
                principal.userId(),
                accountId,
                request.symbol(),
                request.side(),
                request.type(),
                request.tif(),
                request.price(),
                request.quantity(),
                request.clientOrderId()));
        return ApiResponse.ok(order, UUID.randomUUID().toString());
    }

    @DeleteMapping({"/orders/{orderId}", "/order/{orderId}"})
    public ApiResponse<OrderView> cancel(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("orderId") long orderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.cancel(principal.userId(), accountId, orderId), UUID.randomUUID().toString());
    }

    @GetMapping({"/orders/open", "/openOrders"})
    public ApiResponse<List<OrderView>> openOrders(@AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.listOpen(accountId), UUID.randomUUID().toString());
    }

    @GetMapping({"/orders", "/allOrders"})
    public ApiResponse<List<OrderView>> history(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String symbol,
            @RequestParam(defaultValue = "500") int limit) {
        UUID accountId = requireSpotAccount(principal.userId());
        List<OrderView> orders = orderService.listHistory(accountId, limit);
        if (symbol != null && !symbol.isBlank()) {
            String sym = symbol.toUpperCase();
            orders = orders.stream().filter(o -> sym.equals(o.symbol())).toList();
        }
        return ApiResponse.ok(orders, UUID.randomUUID().toString());
    }

    @GetMapping("/orders/{orderId}")
    public ApiResponse<OrderView> get(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("orderId") long orderId) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderService.get(accountId, orderId), UUID.randomUUID().toString());
    }

    @GetMapping("/markets")
    public ApiResponse<List<Map<String, Object>>> markets() {
        List<Map<String, Object>> symbols = jdbc.query(
                """
                SELECT symbol, base_asset, quote_asset, price_scale, qty_scale, status,
                       min_qty, min_notional, maker_fee_bps, taker_fee_bps
                FROM symbols ORDER BY symbol
                """,
                (rs, i) -> Map.of(
                        "symbol", rs.getString("symbol"),
                        "baseAsset", rs.getString("base_asset"),
                        "quoteAsset", rs.getString("quote_asset"),
                        "priceScale", rs.getInt("price_scale"),
                        "qtyScale", rs.getInt("qty_scale"),
                        "status", rs.getString("status"),
                        "minQty", rs.getBigDecimal("min_qty"),
                        "minNotional", rs.getBigDecimal("min_notional"),
                        "makerFeeBps", rs.getInt("maker_fee_bps"),
                        "takerFeeBps", rs.getInt("taker_fee_bps")));
        return ApiResponse.ok(symbols, UUID.randomUUID().toString());
    }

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
