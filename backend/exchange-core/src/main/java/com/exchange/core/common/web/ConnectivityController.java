package com.exchange.core.common.web;

import com.exchange.core.common.api.ApiResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot connectivity endpoints: {@code GET /api/v3/ping}, {@code GET /api/v3/time}.
 */
@RestController
@RequestMapping("/api/v1")
public class ConnectivityController {

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        return ApiResponse.ok(Map.of(), UUID.randomUUID().toString());
    }

    @GetMapping("/time")
    public ApiResponse<Map<String, Object>> time() {
        return ApiResponse.ok(
                Map.of("serverTime", System.currentTimeMillis()),
                UUID.randomUUID().toString());
    }
}
