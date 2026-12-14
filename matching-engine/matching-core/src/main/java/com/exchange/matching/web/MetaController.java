package com.exchange.matching.web;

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
                "service", "matching-core",
                "phase", "M0",
                "note", "Matching logic not implemented in M0 — skeleton only");
    }
}
