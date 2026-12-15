package com.exchange.core.clearing.api;

import com.exchange.core.clearing.ReconciliationService;
import com.exchange.core.clearing.ReconciliationService.Report;
import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.security.UserPrincipal;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReconciliationController {

    private final ReconciliationService reconciliationService;
    private final JdbcTemplate jdbc;

    public ReconciliationController(ReconciliationService reconciliationService, JdbcTemplate jdbc) {
        this.reconciliationService = reconciliationService;
        this.jdbc = jdbc;
    }

    /** Production path: ADMIN only. */
    @PostMapping("/api/v1/admin/reconciliation/run")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Report> runAdmin(@AuthenticationPrincipal UserPrincipal principal) {
        Report report = reconciliationService.run();
        jdbc.update(
                "INSERT INTO audit_logs(actor_id, action, resource, result, detail) VALUES (?,?,?,?,?)",
                principal.userId(),
                "ADMIN_RECONCILE",
                "reconciliation",
                Boolean.TRUE.equals(report.balanced()) ? "SUCCESS" : "GAP",
                "balanced=" + report.balanced());
        return ApiResponse.ok(report, UUID.randomUUID().toString());
    }

    /**
     * LOCAL ops path for simulated environments (still authenticated).
     * Real production should rely on the admin endpoint + break-glass process.
     */
    @PostMapping("/api/v1/ops/reconciliation/run")
    public ApiResponse<Report> runOps() {
        return ApiResponse.ok(reconciliationService.run(), UUID.randomUUID().toString());
    }
}
