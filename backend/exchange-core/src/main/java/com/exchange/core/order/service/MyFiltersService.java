package com.exchange.core.order.service;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.common.ratelimit.OrderCountLimitService;
import com.exchange.core.common.ratelimit.RateLimitProperties;
import com.exchange.core.common.ratelimit.RateLimitService;
import com.exchange.core.order.domain.MaxAssetRules;
import com.exchange.core.order.filter.SymbolRules;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /api/v3/myFilters}: account-relevant filters for a symbol.
 */
@Service
public class MyFiltersService {

    private final SymbolCatalog symbolCatalog;
    private final JdbcTemplate jdbc;
    private final OrderCountLimitService orderCountLimitService;
    private final RateLimitService rateLimitService;
    private final RateLimitProperties rateLimitProperties;

    public MyFiltersService(
            SymbolCatalog symbolCatalog,
            JdbcTemplate jdbc,
            OrderCountLimitService orderCountLimitService,
            RateLimitService rateLimitService,
            RateLimitProperties rateLimitProperties) {
        this.symbolCatalog = symbolCatalog;
        this.jdbc = jdbc;
        this.orderCountLimitService = orderCountLimitService;
        this.rateLimitService = rateLimitService;
        this.rateLimitProperties = rateLimitProperties;
    }

    public Map<String, Object> myFilters(UUID accountId, String symbol, String rateLimitBucket) {
        if (symbol == null || symbol.isBlank()) {
            throw new BusinessException("SYMBOL_REQUIRED", "symbol is required", HttpStatus.BAD_REQUEST);
        }
        SymbolRules rules = symbolCatalog.requireTrading(symbol.trim().toUpperCase());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exchangeFilters", exchangeFilters());
        out.put("symbolFilters", symbolCatalog.symbolFilters(rules));
        out.put("assetFilters", MaxAssetRules.toAssetFilterMaps(loadMaxAssetLimits(accountId)));
        out.put("rateLimits", rateLimits(accountId, rateLimitBucket));
        return out;
    }

    public Map<String, BigDecimal> loadMaxAssetLimits(UUID accountId) {
        if (accountId == null) {
            return Map.of();
        }
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT asset_code, max_qty
                FROM account_max_asset_filters
                WHERE account_id = ?
                ORDER BY asset_code
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("asset", rs.getString("asset_code"));
                    m.put("limit", rs.getBigDecimal("max_qty"));
                    return m;
                },
                accountId);
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            out.put((String) row.get("asset"), (BigDecimal) row.get("limit"));
        }
        return out;
    }

    /** LOCAL ops: upsert account MAX_ASSET for smoke / risk experiments. */
    public void upsertMaxAsset(UUID accountId, String assetCode, BigDecimal maxQty) {
        if (accountId == null || assetCode == null || assetCode.isBlank()) {
            throw new BusinessException("PARAM_EXCEPTION", "accountId/asset required", HttpStatus.BAD_REQUEST);
        }
        if (maxQty == null || maxQty.signum() <= 0) {
            throw new BusinessException("PARAM_EXCEPTION", "maxQty must be positive", HttpStatus.BAD_REQUEST);
        }
        String asset = assetCode.trim().toUpperCase();
        int n = jdbc.update(
                """
                INSERT INTO account_max_asset_filters (account_id, asset_code, max_qty)
                VALUES (?, ?, ?)
                ON CONFLICT (account_id, asset_code)
                DO UPDATE SET max_qty = EXCLUDED.max_qty, updated_at = NOW()
                """,
                accountId,
                asset,
                maxQty);
        if (n < 1) {
            throw new BusinessException("FILTER_UPSERT_FAILED", "failed to upsert MAX_ASSET", HttpStatus.CONFLICT);
        }
    }

    private static List<Map<String, Object>> exchangeFilters() {
        Map<String, Object> maxOrders = new LinkedHashMap<>();
        maxOrders.put("filterType", "EXCHANGE_MAX_NUM_ORDERS");
        maxOrders.put("maxNumOrders", 1000);
        return List.of(maxOrders);
    }

    private List<Map<String, Object>> rateLimits(UUID accountId, String rateLimitBucket) {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> weight = new LinkedHashMap<>();
        weight.put("rateLimitType", "REQUEST_WEIGHT");
        weight.put("interval", "MINUTE");
        weight.put("intervalNum", 1);
        weight.put("limit", rateLimitProperties.getRequestsPerMinute());
        weight.put("count", rateLimitService.currentUsedWeight(rateLimitBucket));
        out.add(weight);
        out.addAll(orderCountLimitService.usage(accountId));
        return out;
    }
}
