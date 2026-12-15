package com.exchange.core.identity.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.identity.apikey.ApiKeyService;
import com.exchange.core.identity.apikey.ApiKeyService.ApiKeyView;
import com.exchange.core.identity.apikey.ApiKeyService.CreatedApiKey;
import com.exchange.core.identity.security.UserPrincipal;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/apiKeys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    public record CreateApiKeyRequest(
            @Size(max = 64) String label,
            @Size(max = 64) String permissions,
            @Size(max = 512) String ipAllowlist) {}

    public record UpdateIpAllowlistRequest(@Size(max = 512) String ipAllowlist) {}

    @PostMapping
    public ApiResponse<CreatedApiKey> create(
            @AuthenticationPrincipal UserPrincipal principal, @RequestBody(required = false) CreateApiKeyRequest req) {
        String label = req == null ? "" : req.label();
        String permissions = req == null ? null : req.permissions();
        String ipAllowlist = req == null ? "" : req.ipAllowlist();
        CreatedApiKey created = apiKeyService.create(principal.userId(), label, permissions, ipAllowlist);
        return ApiResponse.ok(created, UUID.randomUUID().toString());
    }

    @GetMapping
    public ApiResponse<List<ApiKeyView>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(apiKeyService.list(principal.userId()), UUID.randomUUID().toString());
    }

    @PutMapping("/{id}/ipAllowlist")
    public ApiResponse<ApiKeyView> updateIpAllowlist(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable("id") UUID id,
            @RequestBody(required = false) UpdateIpAllowlistRequest req) {
        String allow = req == null ? "" : req.ipAllowlist();
        return ApiResponse.ok(
                apiKeyService.updateIpAllowlist(principal.userId(), id, allow), UUID.randomUUID().toString());
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> revoke(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable("id") UUID id) {
        apiKeyService.revoke(principal.userId(), id);
        return ApiResponse.ok(null, UUID.randomUUID().toString());
    }
}
