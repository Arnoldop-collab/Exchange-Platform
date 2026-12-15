package com.exchange.core.admin.api;

import com.exchange.core.admin.AdminQueryService;
import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.security.UserPrincipal;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-mostly ops/risk console APIs (Binance-style internal ops surface — LOCAL slice).
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('ADMIN','RISK')")
public class AdminController {

    private final AdminQueryService adminQueryService;

    public AdminController(AdminQueryService adminQueryService) {
        this.adminQueryService = adminQueryService;
    }

    public record StatusRequest(@NotBlank String status) {}

    @GetMapping("/audit-logs")
    public ApiResponse<List<Map<String, Object>>> auditLogs(
            @RequestParam(required = false) String action, @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(adminQueryService.auditLogs(action, limit), UUID.randomUUID().toString());
    }

    @GetMapping("/users")
    public ApiResponse<List<Map<String, Object>>> users(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(adminQueryService.users(limit), UUID.randomUUID().toString());
    }

    @GetMapping("/orders")
    public ApiResponse<List<Map<String, Object>>> orders(
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(adminQueryService.orders(symbol, status, limit), UUID.randomUUID().toString());
    }

    /** Disable/enable user — ADMIN only (not RISK). */
    @PutMapping("/users/{userId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> updateStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID userId,
            @RequestBody StatusRequest request) {
        return ApiResponse.ok(
                adminQueryService.updateUserStatus(principal.userId(), userId, request.status()),
                UUID.randomUUID().toString());
    }
}
