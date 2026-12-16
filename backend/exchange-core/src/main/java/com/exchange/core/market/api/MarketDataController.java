package com.exchange.core.market.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.market.MarketDataService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public market data REST (Binance Spot style paths under /api/v1).
 */
@RestController
@RequestMapping("/api/v1")
public class MarketDataController {

    private final MarketDataService marketDataService;

    public MarketDataController(MarketDataService marketDataService) {
        this.marketDataService = marketDataService;
    }

    @GetMapping("/ticker/24hr")
    public ApiResponse<Map<String, Object>> ticker24hr(@RequestParam String symbol) {
        return ApiResponse.ok(marketDataService.ticker(symbol), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style best bid/ask.
     * Declared before {@code /ticker/{symbol}} so {@code bookTicker} is not captured as a symbol.
     */
    @GetMapping({"/ticker/bookTicker", "/bookTicker"})
    public ApiResponse<Map<String, Object>> bookTicker(@RequestParam String symbol) {
        requireSymbol(symbol);
        return ApiResponse.ok(marketDataService.bookTicker(symbol), UUID.randomUUID().toString());
    }

    /** Binance Spot–style last price (optional symbol; omit for all). */
    @GetMapping({"/ticker/price", "/ticker/price/"})
    public ApiResponse<?> tickerPrice(@RequestParam(required = false) String symbol) {
        if (symbol == null || symbol.isBlank()) {
            return ApiResponse.ok(marketDataService.symbolPrices(), UUID.randomUUID().toString());
        }
        return ApiResponse.ok(marketDataService.symbolPrice(symbol), UUID.randomUUID().toString());
    }

    /** Binance Spot–style volume-weighted average price (default last 5 minutes). */
    @GetMapping("/avgPrice")
    public ApiResponse<Map<String, Object>> avgPrice(
            @RequestParam String symbol, @RequestParam(defaultValue = "5") int mins) {
        requireSymbol(symbol);
        return ApiResponse.ok(marketDataService.avgPrice(symbol, mins), UUID.randomUUID().toString());
    }

    @GetMapping("/ticker/{symbol}")
    public ApiResponse<Map<String, Object>> tickerBySymbol(@PathVariable("symbol") String symbol) {
        return ApiResponse.ok(marketDataService.ticker(symbol), UUID.randomUUID().toString());
    }

    @GetMapping("/depth")
    public ApiResponse<Map<String, Object>> depth(
            @RequestParam String symbol, @RequestParam(defaultValue = "20") int limit) {
        requireSymbol(symbol);
        return ApiResponse.ok(marketDataService.depth(symbol, limit), UUID.randomUUID().toString());
    }

    @GetMapping("/trades/public")
    public ApiResponse<List<Map<String, Object>>> publicTrades(
            @RequestParam String symbol, @RequestParam(defaultValue = "500") int limit) {
        requireSymbol(symbol);
        return ApiResponse.ok(marketDataService.recentTrades(symbol, limit), UUID.randomUUID().toString());
    }

    @GetMapping("/klines")
    public ApiResponse<List<List<Object>>> klines(
            @RequestParam String symbol,
            @RequestParam(defaultValue = "1m") String interval,
            @RequestParam(defaultValue = "500") int limit) {
        requireSymbol(symbol);
        return ApiResponse.ok(marketDataService.klines(symbol, interval, limit), UUID.randomUUID().toString());
    }

    /** Supported LOCAL intervals (Binance Spot naming subset). */
    @GetMapping("/klines/intervals")
    public ApiResponse<List<String>> klineIntervals() {
        return ApiResponse.ok(com.exchange.core.market.KlineInterval.SUPPORTED, UUID.randomUUID().toString());
    }

    private static void requireSymbol(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            throw new BusinessException("SYMBOL_REQUIRED", "symbol is required", HttpStatus.BAD_REQUEST);
        }
    }
}
