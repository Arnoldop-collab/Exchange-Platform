package com.exchange.core.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @Size(max = 64) String displayName) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            String totpCode) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record LogoutRequest(String refreshToken) {}

    public record TokenResponse(
            String accessToken,
            String tokenType,
            long expiresInSeconds,
            String refreshToken,
            long refreshExpiresInSeconds,
            UserProfile user) {}

    public record UserProfile(
            UUID userId,
            String email,
            String displayName,
            String status,
            List<String> roles,
            UUID spotAccountId,
            boolean mfaEnabled) {}
}
