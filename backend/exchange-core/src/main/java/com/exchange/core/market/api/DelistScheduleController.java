package com.exchange.core.market.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.market.DelistScheduleService;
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
 * Binance Spot {@code GET /sapi/v1/spot/delist-schedule} + LOCAL schedule ops.
 */
@RestController
@RequestMapping("/api/v1")
public class DelistScheduleController {

    private final DelistScheduleService delistScheduleService;

    public DelistScheduleController(DelistScheduleService delistScheduleService) {
        this.delistScheduleService = delistScheduleService;
    }

    @GetMapping({"/spot/delist-schedule", "/sapi/spot/delist-schedule"})
    public ApiResponse<List<Map<String, Object>>> delistSchedule() {
        return ApiResponse.ok(delistScheduleService.list(), UUID.randomUUID().toString());
    }

    /** LOCAL ops: schedule Spot symbol delist (sets BREAK + cancels open orders when due). */
    @PostMapping({"/ops/spot/delist-schedule", "/spot/delist-schedule"})
    public ApiResponse<Map<String, Object>> schedule(@RequestBody ScheduleRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(
                delistScheduleService.schedule(body.delistTime(), body.symbols()),
                UUID.randomUUID().toString());
    }

    /** LOCAL ops: restore symbol to TRADING after delist. */
    @PostMapping({"/ops/spot/relist", "/spot/relist"})
    public ApiResponse<Map<String, Object>> relist(@RequestBody RelistRequest body) {
        if (body == null) {
            throw new BusinessException("BODY_REQUIRED", "request body required", HttpStatus.BAD_REQUEST);
        }
        return ApiResponse.ok(delistScheduleService.relist(body.symbol()), UUID.randomUUID().toString());
    }

    public record ScheduleRequest(long delistTime, List<String> symbols) {}

    public record RelistRequest(String symbol) {}
}
