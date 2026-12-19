package com.exchange.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exchange.core.common.api.BusinessException;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

class SpotAssetTagsServiceTest {

    @Test
    void parseTagFilterTrimsAndSplits() {
        assertEquals(Set.of(), SpotAssetTagsService.parseTagFilter(null));
        assertEquals(Set.of(), SpotAssetTagsService.parseTagFilter("  "));
        assertEquals(Set.of("BSC", "Layer1_Layer2"), SpotAssetTagsService.parseTagFilter(" BSC , Layer1_Layer2 "));
    }

    @Test
    @SuppressWarnings("unchecked")
    void listProjectsTagsAndOrFilter() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("FROM assets")) {
                Map<String, Object> btc = new LinkedHashMap<>();
                btc.put("code", "BTC");
                btc.put("name", "Bitcoin");
                Map<String, Object> usdt = new LinkedHashMap<>();
                usdt.put("code", "USDT");
                usdt.put("name", "Tether USD");
                Map<String, Object> eth = new LinkedHashMap<>();
                eth.put("code", "ETH");
                eth.put("name", "Ethereum");
                return List.of(btc, eth, usdt);
            }
            throw new AssertionError(sql);
        });
        when(jdbc.query(anyString(), any(ResultSetExtractor.class))).thenAnswer(inv -> {
            ResultSetExtractor<?> ex = inv.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.next()).thenReturn(true, true, true, false);
            when(rs.getString("asset_code")).thenReturn("BNB", "BNB", "BTC");
            when(rs.getString("tag")).thenReturn("BSC", "Layer1_Layer2", "Layer1_Layer2");
            return ex.extractData(rs);
        });

        SpotAssetTagsService svc = new SpotAssetTagsService(jdbc);
        List<Map<String, Object>> all = svc.list(null);
        assertEquals(3, all.size());
        assertEquals("BTC", all.get(0).get("assetCode"));
        assertEquals(true, all.get(0).get("trading"));
        assertEquals(List.of("Layer1_Layer2"), all.get(0).get("tags"));
        assertEquals(List.of(), all.get(1).get("tags")); // ETH has no tags in stub
        assertEquals(List.of(), all.get(2).get("tags"));

        List<Map<String, Object>> filtered = svc.list("BSC, Layer1_Layer2");
        assertEquals(1, filtered.size());
        assertEquals("BTC", filtered.get(0).get("assetCode"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void replaceTagsRejectsUnknownAsset() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq("NOSUCH"))).thenReturn(null);
        SpotAssetTagsService svc = new SpotAssetTagsService(jdbc);
        BusinessException ex =
                assertThrows(BusinessException.class, () -> svc.replaceTags("NOSUCH", List.of("BSC")));
        assertEquals("ASSET_NOT_FOUND", ex.getCode());
    }

    @Test
    void normalizeTagsDedupes() {
        assertEquals(List.of("BSC", "Layer1"), SpotAssetTagsService.normalizeTags(List.of(" BSC ", "BSC", "Layer1")));
        assertTrue(SpotAssetTagsService.normalizeTags(null).isEmpty());
    }
}
