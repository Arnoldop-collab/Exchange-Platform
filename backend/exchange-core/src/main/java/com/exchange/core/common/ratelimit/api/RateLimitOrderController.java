package com.exchange.core.common.ratelimit.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.identity.security.UserPrincipal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot–style unfilled order count query ({@code GET /api/v1/rateLimit/order}).
 */
@RestController
@RequestMapping("/api/v1")
public class RateLimitOrderController {

    private final OrderCountLimitService orderCountLimitService;
    private final JdbcTemplate jdbc;

    public RateLimitOrderController(OrderCountLimitService orderCountLimitService, JdbcTemplate jdbc) {
        this.orderCountLimitService = orderCountLimitService;
        this.jdbc = jdbc;
    }

    @GetMapping("/rateLimit/order")
    public ApiResponse<List<Map<String, Object>>> orderCount(
            @AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        return ApiResponse.ok(orderCountLimitService.usage(accountId), UUID.randomUUID().toString());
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
