package com.exchange.core.userdata.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.userdata.UserDataStreamService;
import com.exchange.core.userdata.UserDataStreamService.ListenKeyRecord;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot–style user data stream listenKey REST:
 * POST create · PUT keepalive · DELETE close.
 */
@RestController
@RequestMapping("/api/v1/userDataStream")
public class UserDataStreamController {

    private final UserDataStreamService streamService;
    private final JdbcTemplate jdbc;

    public UserDataStreamController(UserDataStreamService streamService, JdbcTemplate jdbc) {
        this.streamService = streamService;
        this.jdbc = jdbc;
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> create(@AuthenticationPrincipal UserPrincipal principal) {
        UUID accountId = requireSpotAccount(principal.userId());
        ListenKeyRecord rec = streamService.create(principal.userId(), accountId);
        return ApiResponse.ok(
                Map.of(
                        "listenKey", rec.listenKey(),
                        "expiresAt", rec.expiresAt().toString()),
                UUID.randomUUID().toString());
    }

    @PutMapping
    public ApiResponse<Map<String, Object>> keepalive(
            @AuthenticationPrincipal UserPrincipal principal, @RequestParam @NotBlank String listenKey) {
        ListenKeyRecord rec = streamService.keepalive(principal.userId(), listenKey);
        return ApiResponse.ok(
                Map.of(
                        "listenKey", rec.listenKey(),
                        "expiresAt", rec.expiresAt().toString()),
                UUID.randomUUID().toString());
    }

    @DeleteMapping
    public ApiResponse<Map<String, Object>> close(
            @AuthenticationPrincipal UserPrincipal principal, @RequestParam @NotBlank String listenKey) {
        streamService.close(principal.userId(), listenKey);
        return ApiResponse.ok(Map.of("listenKey", listenKey, "closed", true), UUID.randomUUID().toString());
    }

    private UUID requireSpotAccount(UUID userId) {
        UUID accountId = jdbc.query(
                "SELECT id FROM accounts WHERE user_id=? AND account_type='SPOT' AND mode='LOCAL' AND status='ACTIVE'",
                rs -> rs.next() ? (UUID) rs.getObject(1) : null,
                userId);
        if (accountId == null) {
            throw new BusinessException("ACCOUNT_INVALID", "Active LOCAL SPOT account required", HttpStatus.BAD_REQUEST);
        }
        return accountId;
    }
}
