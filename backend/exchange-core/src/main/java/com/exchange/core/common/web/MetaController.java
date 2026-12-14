package com.exchange.core.common.web;

import com.exchange.core.common.api.ApiResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/meta")
public class MetaController {

    @GetMapping
    public ApiResponse<Map<String, Object>> meta() {
        return ApiResponse.ok(
                Map.of(
                        "service", "exchange-core",
                        "phase", "M0",
                        "modules", new String[] {
                            "account", "identity", "trading", "order", "asset", "ledger",
                            "clearing", "wallet", "market", "risk", "futures", "admin", "common"
                        }),
                UUID.randomUUID().toString());
    }
}
