package com.exchange.core.identity.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.mfa.MfaService;
import com.exchange.core.identity.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/mfa")
public class MfaController {

    private final MfaService mfaService;

    public MfaController(MfaService mfaService) {
        this.mfaService = mfaService;
    }

    public record TotpCodeRequest(@NotBlank String totpCode) {}

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(mfaService.status(principal.userId()), UUID.randomUUID().toString());
    }

    @PostMapping("/setup")
    public ApiResponse<Map<String, Object>> setup(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(
                mfaService.setup(principal.userId(), principal.email()), UUID.randomUUID().toString());
    }

    @PostMapping("/enable")
    public ApiResponse<Map<String, Object>> enable(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody TotpCodeRequest request) {
        return ApiResponse.ok(
                mfaService.enable(principal.userId(), request.totpCode()), UUID.randomUUID().toString());
    }

    @PostMapping("/disable")
    public ApiResponse<Map<String, Object>> disable(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody TotpCodeRequest request) {
        mfaService.disable(principal.userId(), request.totpCode());
        return ApiResponse.ok(Map.of("enabled", false), UUID.randomUUID().toString());
    }

    /** Regenerate one-time backup codes (requires TOTP; previous unused codes are revoked). */
    @PostMapping("/backup-codes/regenerate")
    public ApiResponse<Map<String, Object>> regenerateBackupCodes(
            @AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody TotpCodeRequest request) {
        return ApiResponse.ok(
                mfaService.regenerateBackupCodes(principal.userId(), request.totpCode()),
                UUID.randomUUID().toString());
    }
}
