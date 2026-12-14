package com.exchange.gateway.web;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/meta")
public class MetaController {

    @GetMapping
    public Map<String, Object> meta() {
        return Map.of(
                "code", "OK",
                "message", "success",
                "data", Map.of(
                        "service", "exchange-gateway",
                        "phase", "M0",
                        "modes", new String[] {"LOCAL", "TESTNET", "MARKET_DATA"}));
    }
}
