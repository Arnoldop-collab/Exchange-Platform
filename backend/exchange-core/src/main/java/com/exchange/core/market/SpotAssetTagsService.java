package com.exchange.core.market;

import com.exchange.core.common.api.BusinessException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot {@code GET /sapi/v1/spot/asset/tags} (MARKET_DATA, LOCAL).
 *
 * <p>Returns ENABLED assets with {@code trading=true}. Optional {@code tag} query uses OR
 * semantics across comma-separated tags (whitespace trimmed).
 */
@Service
public class SpotAssetTagsService {

    private final JdbcTemplate jdbc;

    public SpotAssetTagsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Binance-shaped list; empty tags array when asset has none. */
    public List<Map<String, Object>> list(String tagFilter) {
        Set<String> wanted = parseTagFilter(tagFilter);
        List<Map<String, Object>> assets = jdbc.query(
                """
                SELECT code, name
                FROM assets
                WHERE status = 'ENABLED'
                ORDER BY code
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", rs.getString("code"));
                    m.put("name", rs.getString("name"));
                    return m;
                });
        Map<String, List<String>> tagsByAsset = loadAllTags();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> a : assets) {
            String code = (String) a.get("code");
            List<String> tags = tagsByAsset.getOrDefault(code, List.of());
            if (!wanted.isEmpty() && tags.stream().noneMatch(wanted::contains)) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("assetCode", code);
            row.put("assetName", a.get("name"));
            // Binance: this endpoint only returns trading=true.
            row.put("trading", true);
            row.put("tags", tags);
            out.add(row);
        }
        return out;
    }

    /**
     * LOCAL ops: replace tags for one ENABLED asset (empty list clears tags).
     *
     * @return projection row after replace
     */
    @Transactional
    public Map<String, Object> replaceTags(String assetCode, List<String> tags) {
        if (assetCode == null || assetCode.isBlank()) {
            throw new BusinessException("ASSET_REQUIRED", "assetCode is required", HttpStatus.BAD_REQUEST);
        }
        String code = assetCode.trim().toUpperCase(Locale.ROOT);
        Integer ok = jdbc.query(
                "SELECT 1 FROM assets WHERE code = ? AND status = 'ENABLED'",
                rs -> rs.next() ? 1 : null,
                code);
        if (ok == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "Unknown asset: " + code, HttpStatus.BAD_REQUEST);
        }
        List<String> normalized = normalizeTags(tags);
        jdbc.update("DELETE FROM asset_spot_tags WHERE asset_code = ?", code);
        for (String tag : normalized) {
            jdbc.update(
                    "INSERT INTO asset_spot_tags (asset_code, tag) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    code,
                    tag);
        }
        String name = jdbc.query(
                "SELECT name FROM assets WHERE code = ?",
                rs -> rs.next() ? rs.getString("name") : code,
                code);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("assetCode", code);
        row.put("assetName", name);
        row.put("trading", true);
        row.put("tags", normalized);
        return row;
    }

    private Map<String, List<String>> loadAllTags() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        jdbc.query(
                """
                SELECT asset_code, tag
                FROM asset_spot_tags
                ORDER BY asset_code, tag
                """,
                rs -> {
                    while (rs.next()) {
                        String code = rs.getString("asset_code");
                        out.computeIfAbsent(code, k -> new ArrayList<>()).add(rs.getString("tag"));
                    }
                    return null;
                });
        return out;
    }

    static Set<String> parseTagFilter(String tagFilter) {
        if (tagFilter == null || tagFilter.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(tagFilter.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    static List<String> normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String t : tags) {
            if (t == null) {
                continue;
            }
            String trimmed = t.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return new ArrayList<>(set);
    }
}
