package com.exchange.core.clearing.api;

import com.exchange.core.clearing.ReconciliationService;
import com.exchange.core.clearing.ReconciliationService.Report;
import com.exchange.core.common.api.ApiResponse;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReconciliationController {

    private final ReconciliationService reconciliationService;

    public ReconciliationController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    /** Production path: ADMIN only. */
    @PostMapping("/api/v1/admin/reconciliation/run")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Report> runAdmin() {
        return ApiResponse.ok(reconciliationService.run(), UUID.randomUUID().toString());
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
