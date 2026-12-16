package com.exchange.core.market.api;

import com.exchange.core.common.api.ApiResponse;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.market.MarketDataService;
import java.util.ArrayList;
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

    /**
     * Binance Spot–style rolling window ticker ({@code GET /api/v3/ticker}).
     * Requires {@code symbol} or {@code symbols}; optional {@code windowSize} (default {@code 1d}).
     */
    @GetMapping("/ticker")
    public ApiResponse<?> tickerRolling(
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String symbols,
            @RequestParam(required = false, defaultValue = "1d") String windowSize,
            @RequestParam(required = false, defaultValue = "FULL") String type) {
        boolean hasSymbol = symbol != null && !symbol.isBlank();
        boolean hasSymbols = symbols != null && !symbols.isBlank();
        if (hasSymbol == hasSymbols) {
            throw new BusinessException(
                    "INVALID_PARAM",
                    "exactly one of symbol or symbols is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (hasSymbols) {
            return ApiResponse.ok(
                    marketDataService.rollingWindowTickers(parseSymbolsJson(symbols), windowSize, type),
                    UUID.randomUUID().toString());
        }
        return ApiResponse.ok(
                marketDataService.rollingWindowTicker(symbol, windowSize, type),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style 24hr ticker: single object when {@code symbol} is set; array when omitted
     * or when {@code symbols} JSON array is provided (mutually exclusive with {@code symbol}).
     */
    @GetMapping("/ticker/24hr")
    public ApiResponse<?> ticker24hr(
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String symbols) {
        boolean hasSymbol = symbol != null && !symbol.isBlank();
        boolean hasSymbols = symbols != null && !symbols.isBlank();
        if (hasSymbol && hasSymbols) {
            throw new BusinessException(
                    "INVALID_PARAM",
                    "symbol and symbols cannot be used together",
                    HttpStatus.BAD_REQUEST);
        }
        if (hasSymbols) {
            return ApiResponse.ok(
                    marketDataService.tickers24hr(parseSymbolsJson(symbols)),
                    UUID.randomUUID().toString());
        }
        if (hasSymbol) {
            return ApiResponse.ok(marketDataService.ticker(symbol), UUID.randomUUID().toString());
        }
        return ApiResponse.ok(marketDataService.tickers24hr(), UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style trading-day ticker. Requires {@code symbol} or {@code symbols}
     * (mutually exclusive). Declared before {@code /ticker/{symbol}}.
     */
    @GetMapping("/ticker/tradingDay")
    public ApiResponse<?> tickerTradingDay(
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String symbols,
            @RequestParam(required = false, defaultValue = "0") String timeZone,
            @RequestParam(required = false, defaultValue = "FULL") String type) {
        boolean hasSymbol = symbol != null && !symbol.isBlank();
        boolean hasSymbols = symbols != null && !symbols.isBlank();
        if (hasSymbol == hasSymbols) {
            throw new BusinessException(
                    "INVALID_PARAM",
                    "exactly one of symbol or symbols is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (hasSymbols) {
            return ApiResponse.ok(
                    marketDataService.tradingDayTickers(parseSymbolsJson(symbols), timeZone, type),
                    UUID.randomUUID().toString());
        }
        return ApiResponse.ok(
                marketDataService.tradingDayTicker(symbol, timeZone, type),
                UUID.randomUUID().toString());
    }

    /**
     * Binance Spot–style best bid/ask.
     * Declared before {@code /ticker/{symbol}} so {@code bookTicker} is not captured as a symbol.
     * Omit both {@code symbol}/{@code symbols} for all TRADING books; they are mutually exclusive.
     */
    @GetMapping({"/ticker/bookTicker", "/bookTicker"})
    public ApiResponse<?> bookTicker(
            @RequestParam(required = false) String symbol,
            @RequestParam(required = false) String symbols) {
        boolean hasSymbol = symbol != null && !symbol.isBlank();
        boolean hasSymbols = symbols != null && !symbols.isBlank();
        if (hasSymbol && hasSymbols) {
            throw new BusinessException(
                    "INVALID_PARAM",
                    "symbol and symbols cannot be used together",
                    HttpStatus.BAD_REQUEST);
        }
        if (hasSymbols) {
            return ApiResponse.ok(
                    marketDataService.bookTickers(parseSymbolsJson(symbols)),
                    UUID.randomUUID().toString());
        }
        if (hasSymbol) {
            return ApiResponse.ok(marketDataService.bookTicker(symbol), UUID.randomUUID().toString());
        }
        return ApiResponse.ok(marketDataService.bookTickersAll(), UUID.randomUUID().toString());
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

    /** Binance Spot–style historical trades (numeric tape id; optional fromId). */
    @GetMapping("/historicalTrades")
    public ApiResponse<List<Map<String, Object>>> historicalTrades(
            @RequestParam String symbol,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) Long fromId) {
        requireSymbol(symbol);
        return ApiResponse.ok(
                marketDataService.historicalTrades(symbol, limit, fromId),
                UUID.randomUUID().toString());
    }

    /** Binance Spot–style aggregate trades (LOCAL consecutive merge). */
    @GetMapping("/aggTrades")
    public ApiResponse<List<Map<String, Object>>> aggTrades(
            @RequestParam String symbol,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) Long fromId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime) {
        requireSymbol(symbol);
        return ApiResponse.ok(
                marketDataService.aggTrades(symbol, limit, fromId, startTime, endTime),
                UUID.randomUUID().toString());
    }

    /** Binance Spot klines; {@code /uiKlines} is a compatible alias. */
    @GetMapping({"/klines", "/uiKlines"})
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

    /** Parses Binance-style {@code symbols=["BTCUSDT","ETHUSDT"]} query value. */
    static List<String> parseSymbolsJson(String raw) {
        String s = raw.trim();
        if (s.length() < 2 || s.charAt(0) != '[' || s.charAt(s.length() - 1) != ']') {
            throw new BusinessException(
                    "INVALID_SYMBOLS",
                    "symbols must be a JSON array string, e.g. [\"BTCUSDT\",\"ETHUSDT\"]",
                    HttpStatus.BAD_REQUEST);
        }
        String inner = s.substring(1, s.length() - 1).trim();
        if (inner.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String part : inner.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) {
                continue;
            }
            if (p.length() >= 2 && p.charAt(0) == '"' && p.charAt(p.length() - 1) == '"') {
                p = p.substring(1, p.length() - 1);
            }
            if (!p.isBlank()) {
                out.add(p);
            }
        }
        return out;
    }
}
