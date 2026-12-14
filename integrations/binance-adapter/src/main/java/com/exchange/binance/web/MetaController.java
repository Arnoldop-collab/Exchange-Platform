package com.exchange.binance.web;

import com.exchange.binance.BinanceTestnetAdapter;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/meta")
public class MetaController {

    private final BinanceTestnetAdapter adapter;

    public MetaController(BinanceTestnetAdapter adapter) {
        this.adapter = adapter;
    }

    @GetMapping
    public Map<String, Object> meta() {
        return Map.of(
                "service", "binance-adapter",
                "phase", "M0",
                "adapter", adapter.name(),
                "enabled", adapter.isEnabled(),
                "note", "No trading calls in M0; keys must come from env only");
    }
}
