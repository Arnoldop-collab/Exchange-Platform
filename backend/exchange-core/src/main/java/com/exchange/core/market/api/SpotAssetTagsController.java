package com.exchange.core.market.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.market.SpotAssetTagsService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot {@code GET /sapi/v1/spot/asset/tags} + LOCAL tag replace ops.
 */
@RestController
@RequestMapping("/api/v1")
public class SpotAssetTagsController {

    private final SpotAssetTagsService spotAssetTagsService;

    public SpotAssetTagsController(SpotAssetTagsService spotAssetTagsService) {
        this.spotAssetTagsService = spotAssetTagsService;
    }

    @GetMapping({"/spot/asset/tags", "/sapi/spot/asset/tags"})
    public ApiResponse<List<Map<String, Object>>> assetTags(
            @RequestParam(required = false) String tag) {
        return ApiResponse.ok(spotAssetTagsService.list(tag), UUID.randomUUID().toString());
    }

    /** LOCAL ops: replace tags for one asset (empty tags clears). */
    @PostMapping({"/ops/spot/asset/tags", "/spot/asset/tags"})
    public ApiResponse<Map<String, Object>> replace(@RequestBody ReplaceRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                spotAssetTagsService.replaceTags(body.assetCode(), body.tags()),
                UUID.randomUUID().toString());
    }

    public record ReplaceRequest(String assetCode, List<String> tags) {}
}
