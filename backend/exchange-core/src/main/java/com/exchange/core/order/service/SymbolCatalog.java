package com.exchange.core.order.service;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SymbolCatalog {

    private final JdbcTemplate jdbc;

    public SymbolCatalog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public SymbolRules requireTrading(String symbol) {
        SymbolRules rules = find(symbol);
        if (rules == null) {
            throw new BusinessException("SYMBOL_NOT_FOUND", "Symbol not found", HttpStatus.BAD_REQUEST);
        }
        if (!"TRADING".equals(rules.status())) {
            throw new BusinessException("SYMBOL_HALTED", "Symbol not trading", HttpStatus.BAD_REQUEST);
        }
        return rules;
    }

    public SymbolRules find(String symbol) {
        return jdbc.query(
                """
                SELECT symbol, base_asset, quote_asset, price_scale, qty_scale,
                       price_tick, qty_step, min_qty, min_notional, status,
                       maker_fee_bps, taker_fee_bps,
                       percent_multiplier_up, percent_multiplier_down,
                       max_num_orders, max_num_algo_orders, avg_price_mins
                FROM symbols WHERE symbol = ?
                """,
                rs -> rs.next() ? mapRules(rs) : null,
                symbol.toUpperCase());
    }

    public List<SymbolRules> listAll() {
        return jdbc.query(
                """
                SELECT symbol, base_asset, quote_asset, price_scale, qty_scale,
                       price_tick, qty_step, min_qty, min_notional, status,
                       maker_fee_bps, taker_fee_bps,
                       percent_multiplier_up, percent_multiplier_down,
                       max_num_orders, max_num_algo_orders, avg_price_mins
                FROM symbols ORDER BY symbol
                """,
                (rs, i) -> mapRules(rs));
    }

    public List<Map<String, Object>> markets() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (SymbolRules r : listAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("symbol", r.symbol());
            m.put("baseAsset", r.baseAsset());
            m.put("quoteAsset", r.quoteAsset());
            m.put("priceScale", r.priceScale());
            m.put("qtyScale", r.qtyScale());
            m.put("priceTick", r.priceTick());
            m.put("qtyStep", r.qtyStep());
            m.put("status", r.status());
            m.put("minQty", r.minQty());
            m.put("minNotional", r.minNotional());
            m.put("makerFeeBps", r.makerFeeBps());
            m.put("takerFeeBps", r.takerFeeBps());
            out.add(m);
        }
        return out;
    }

    /** Binance Spot–style exchangeInfo payload (LOCAL filters + capability flags). */
    public Map<String, Object> exchangeInfo(String symbolFilter) {
        return exchangeInfo(symbolFilter, null);
    }

    /**
     * Binance Spot {@code GET /api/v3/exchangeInfo}: optional {@code symbol} or {@code symbols}
     * (JSON array string). Both together are rejected.
     */
    public Map<String, Object> exchangeInfo(String symbolFilter, String symbolsJson) {
        boolean hasSymbol = symbolFilter != null && !symbolFilter.isBlank();
        boolean hasSymbols = symbolsJson != null && !symbolsJson.isBlank();
        if (hasSymbol && hasSymbols) {
            throw new BusinessException(
                    "INVALID_PARAMS",
                    "symbol and symbols cannot both be provided",
                    HttpStatus.BAD_REQUEST);
        }
        List<SymbolRules> rules = listAll();
        if (hasSymbol) {
            String sym = symbolFilter.trim().toUpperCase();
            rules = rules.stream().filter(r -> sym.equals(r.symbol())).toList();
        } else if (hasSymbols) {
            java.util.Set<String> wanted = parseSymbolsJson(symbolsJson);
            rules = rules.stream().filter(r -> wanted.contains(r.symbol())).toList();
        }
        List<Map<String, Object>> symbols = new ArrayList<>();
        for (SymbolRules r : rules) {
            symbols.add(toExchangeSymbol(r));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timezone", "UTC");
        body.put("serverTime", System.currentTimeMillis());
        body.put(
                "rateLimits",
                List.of(
                        Map.of(
                                "rateLimitType",
                                "REQUEST_WEIGHT",
                                "interval",
                                "MINUTE",
                                "intervalNum",
                                1,
                                "limit",
                                1200),
                        Map.of(
                                "rateLimitType",
                                "ORDERS",
                                "interval",
                                "SECOND",
                                "intervalNum",
                                10,
                                "limit",
                                OrderCountLimitService.LIMIT_10S),
                        Map.of(
                                "rateLimitType",
                                "ORDERS",
                                "interval",
                                "DAY",
                                "intervalNum",
                                1,
                                "limit",
                                OrderCountLimitService.LIMIT_1D)));
        body.put("exchangeFilters", List.of());
        body.put("symbols", symbols);
        List<Map<String, Object>> sors = buildSors(rules);
        if (!sors.isEmpty()) {
            body.put("sors", sors);
        }
        return body;
    }

    /**
     * Binance Spot SOR groups: same base asset + interchangeable quotes.
     * LOCAL: declare single-symbol groups so {@code POST /sor/order} is discoverable.
     */
    static List<Map<String, Object>> buildSors(List<SymbolRules> rules) {
        Map<String, List<String>> byBase = new LinkedHashMap<>();
        for (SymbolRules r : rules) {
            if (!"TRADING".equalsIgnoreCase(r.status())) {
                continue;
            }
            byBase.computeIfAbsent(r.baseAsset(), k -> new ArrayList<>()).add(r.symbol());
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : byBase.entrySet()) {
            List<String> syms = e.getValue().stream().sorted().toList();
            if (syms.isEmpty()) {
                continue;
            }
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("baseAsset", e.getKey());
            g.put("symbols", syms);
            out.add(g);
        }
        return out;
    }

    /** Symbol must appear in a SOR group (LOCAL: any TRADING symbol with a base group). */
    public void requireSorEligible(String symbol) {
        SymbolRules r = requireTrading(symbol);
        List<Map<String, Object>> sors = buildSors(listAll());
        boolean ok = sors.stream().anyMatch(g -> {
            @SuppressWarnings("unchecked")
            List<String> syms = (List<String>) g.get("symbols");
            return syms != null && syms.contains(r.symbol());
        });
        if (!ok) {
            throw new BusinessException(
                    "SOR_DISABLED", "SOR is not available for symbol " + r.symbol(), HttpStatus.BAD_REQUEST);
        }
    }

    /** Package-visible for unit tests. */
    static Map<String, Object> toExchangeSymbol(SymbolRules r) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("symbol", r.symbol());
        s.put("status", r.status());
        s.put("baseAsset", r.baseAsset());
        s.put("quoteAsset", r.quoteAsset());
        s.put("baseAssetPrecision", r.qtyScale());
        s.put("quoteAssetPrecision", r.priceScale());
        s.put("quotePrecision", r.priceScale());
        s.put(
                "orderTypes",
                List.of(
                        "LIMIT",
                        "LIMIT_MAKER",
                        "MARKET",
                        "STOP_LOSS",
                        "STOP_LOSS_LIMIT",
                        "TAKE_PROFIT",
                        "TAKE_PROFIT_LIMIT"));
        s.put("icebergAllowed", true);
        s.put("ocoAllowed", true);
        s.put("otoAllowed", true);
        s.put("otocoAllowed", true);
        s.put("opoAllowed", true);
        s.put("quoteOrderQtyMarketAllowed", true);
        s.put("allowTrailingStop", true);
        s.put("cancelReplaceAllowed", true);
        s.put("amendAllowed", true);
        s.put("isSpotTradingAllowed", "TRADING".equalsIgnoreCase(r.status()));
        s.put("isMarginTradingAllowed", false);
        s.put("permissions", List.of("SPOT"));
        s.put("defaultSelfTradePreventionMode", "EXPIRE_TAKER");
        s.put(
                "allowedSelfTradePreventionModes",
                List.of("NONE", "EXPIRE_TAKER", "EXPIRE_MAKER", "EXPIRE_BOTH", "DECREMENT"));
        s.put("filters", symbolFilters(r));
        return s;
    }

    /** Symbol filters shared by exchangeInfo and myFilters. */
    public static List<Map<String, Object>> symbolFilters(SymbolRules r) {
        return List.of(
                priceFilter(r),
                percentPriceFilter(r),
                lotSizeFilter(r),
                minNotionalFilter(r),
                maxNumOrdersFilter(r),
                maxNumAlgoOrdersFilter(r),
                trailingDeltaFilter(),
                icebergPartsFilter(),
                maxNumIcebergOrdersFilter());
    }

    /** Parse Binance-style {@code symbols=["BTCUSDT","ETHUSDT"]} query value. */
    static java.util.Set<String> parseSymbolsJson(String raw) {
        String t = raw.trim();
        if (!t.startsWith("[") || !t.endsWith("]")) {
            throw new BusinessException(
                    "INVALID_SYMBOLS",
                    "symbols must be a JSON array string, e.g. [\"BTCUSDT\",\"ETHUSDT\"]",
                    HttpStatus.BAD_REQUEST);
        }
        String inner = t.substring(1, t.length() - 1).trim();
        if (inner.isEmpty()) {
            throw new BusinessException("INVALID_SYMBOLS", "symbols array is empty", HttpStatus.BAD_REQUEST);
        }
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String part : inner.split(",")) {
            String p = part.trim();
            if (p.startsWith("\"") && p.endsWith("\"") && p.length() >= 2) {
                p = p.substring(1, p.length() - 1);
            }
            if (p.isBlank()) {
                continue;
            }
            out.add(p.toUpperCase());
        }
        if (out.isEmpty()) {
            throw new BusinessException("INVALID_SYMBOLS", "symbols array is empty", HttpStatus.BAD_REQUEST);
        }
        return out;
    }

    private static Map<String, Object> priceFilter(SymbolRules r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "PRICE_FILTER");
        f.put("minPrice", plain(r.priceTick()));
        f.put("maxPrice", "100000000");
        f.put("tickSize", plain(r.priceTick()));
        return f;
    }

    private static Map<String, Object> lotSizeFilter(SymbolRules r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "LOT_SIZE");
        f.put("minQty", plain(r.minQty()));
        f.put("maxQty", "9000000000");
        f.put("stepSize", plain(r.qtyStep()));
        return f;
    }

    private static Map<String, Object> minNotionalFilter(SymbolRules r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "MIN_NOTIONAL");
        f.put("minNotional", plain(r.minNotional()));
        f.put("applyToMarket", false);
        f.put("avgPriceMins", r.avgPriceMins());
        return f;
    }

    private static Map<String, Object> percentPriceFilter(SymbolRules r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "PERCENT_PRICE");
        f.put("multiplierUp", plain(r.percentMultiplierUp()));
        f.put("multiplierDown", plain(r.percentMultiplierDown()));
        f.put("avgPriceMins", r.avgPriceMins());
        return f;
    }

    private static Map<String, Object> maxNumOrdersFilter(SymbolRules r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "MAX_NUM_ORDERS");
        f.put("maxNumOrders", r.maxNumOrders());
        return f;
    }

    private static Map<String, Object> maxNumAlgoOrdersFilter(SymbolRules r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "MAX_NUM_ALGO_ORDERS");
        f.put("maxNumAlgoOrders", r.maxNumAlgoOrders());
        return f;
    }

    private static Map<String, Object> trailingDeltaFilter() {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "TRAILING_DELTA");
        f.put("minTrailingAboveDelta", com.exchange.core.order.domain.TrailingStopRules.MIN_TRAILING_ABOVE_DELTA);
        f.put("maxTrailingAboveDelta", com.exchange.core.order.domain.TrailingStopRules.MAX_TRAILING_ABOVE_DELTA);
        f.put("minTrailingBelowDelta", com.exchange.core.order.domain.TrailingStopRules.MIN_TRAILING_BELOW_DELTA);
        f.put("maxTrailingBelowDelta", com.exchange.core.order.domain.TrailingStopRules.MAX_TRAILING_BELOW_DELTA);
        return f;
    }

    private static Map<String, Object> icebergPartsFilter() {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "ICEBERG_PARTS");
        f.put("limit", com.exchange.core.order.domain.IcebergRules.DEFAULT_PARTS_LIMIT);
        return f;
    }

    private static Map<String, Object> maxNumIcebergOrdersFilter() {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("filterType", "MAX_NUM_ICEBERG_ORDERS");
        f.put(
                "maxNumIcebergOrders",
                com.exchange.core.order.domain.IcebergRules.DEFAULT_MAX_NUM_ICEBERG_ORDERS);
        return f;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private static SymbolRules mapRules(java.sql.ResultSet rs) throws java.sql.SQLException {
        BigDecimal up = rs.getBigDecimal("percent_multiplier_up");
        BigDecimal down = rs.getBigDecimal("percent_multiplier_down");
        if (up == null) {
            up = new BigDecimal("5");
        }
        if (down == null) {
            down = new BigDecimal("0.2");
        }
        int maxOrders = rs.getInt("max_num_orders");
        if (rs.wasNull() || maxOrders <= 0) {
            maxOrders = 200;
        }
        int maxAlgo = rs.getInt("max_num_algo_orders");
        if (rs.wasNull() || maxAlgo <= 0) {
            maxAlgo = 5;
        }
        int avgMins = rs.getInt("avg_price_mins");
        if (rs.wasNull() || avgMins < 0) {
            avgMins = 0;
        }
        return new SymbolRules(
                rs.getString("symbol"),
                rs.getString("base_asset"),
                rs.getString("quote_asset"),
                rs.getInt("price_scale"),
                rs.getInt("qty_scale"),
                rs.getBigDecimal("price_tick"),
                rs.getBigDecimal("qty_step"),
                rs.getBigDecimal("min_qty"),
                rs.getBigDecimal("min_notional"),
                rs.getString("status"),
                rs.getInt("maker_fee_bps"),
                rs.getInt("taker_fee_bps"),
                up,
                down,
                maxOrders,
                maxAlgo,
                avgMins);
    }
}
