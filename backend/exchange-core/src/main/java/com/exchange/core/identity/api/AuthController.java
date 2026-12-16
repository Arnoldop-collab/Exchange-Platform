package com.exchange.core.identity.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.api.AuthDtos.LoginRequest;
import com.exchange.core.identity.api.AuthDtos.LogoutRequest;
import com.exchange.core.identity.api.AuthDtos.RefreshRequest;
import com.exchange.core.identity.api.AuthDtos.RegisterRequest;
import com.exchange.core.identity.api.AuthDtos.TokenResponse;
import com.exchange.core.identity.api.AuthDtos.UserProfile;
import com.exchange.core.identity.security.UserPrincipal;
import com.exchange.core.identity.service.AuthService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ApiResponse<TokenResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request), UUID.randomUUID().toString());
    }

    @PostMapping("/login")
    public ApiResponse<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request), UUID.randomUUID().toString());
    }

    @GetMapping("/me")
    public ApiResponse<UserProfile> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(authService.me(principal.userId()), UUID.randomUUID().toString());
    }

    /** Rotate refresh token; returns new access + refresh pair. */
    @PostMapping("/refresh")
    public ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request.refreshToken()), UUID.randomUUID().toString());
    }

    /**
     * Revoke refresh token. With Bearer auth and empty body, revokes all refresh tokens for the
     * user. Without Bearer, {@code refreshToken} is required.
     */
    @PostMapping("/logout")
    public ApiResponse<Map<String, Object>> logout(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody(required = false) LogoutRequest request) {
        String refresh = request == null ? null : request.refreshToken();
        UUID userId = principal == null ? null : principal.userId();
        authService.logout(userId, refresh);
        return ApiResponse.ok(Map.of("loggedOut", true), UUID.randomUUID().toString());
    }
}
