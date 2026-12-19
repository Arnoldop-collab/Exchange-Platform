package com.exchange.core.market.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.market.OpenSymbolListService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Binance Spot {@code GET /sapi/v1/spot/open-symbol-list} + LOCAL schedule ops.
 */
@RestController
@RequestMapping("/api/v1")
public class OpenSymbolListController {

    private final OpenSymbolListService openSymbolListService;

    public OpenSymbolListController(OpenSymbolListService openSymbolListService) {
        this.openSymbolListService = openSymbolListService;
    }

    @GetMapping({"/spot/open-symbol-list", "/sapi/spot/open-symbol-list"})
    public ApiResponse<List<Map<String, Object>>> openSymbolList() {
        return ApiResponse.ok(openSymbolListService.list(), UUID.randomUUID().toString());
    }

    /** LOCAL ops: schedule Spot symbols to open (sets PRE_TRADING until due → TRADING). */
    @PostMapping({"/ops/spot/open-symbol-list", "/spot/open-symbol-list"})
    public ApiResponse<Map<String, Object>> schedule(@RequestBody ScheduleRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                openSymbolListService.schedule(body.openTime(), body.symbols()),
                UUID.randomUUID().toString());
    }

    public record ScheduleRequest(long openTime, List<String> symbols) {}
}
