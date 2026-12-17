package com.exchange.core.clearing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

class ReconciliationServicePersistTest {

    @Test
    void runAndPersistInsertsRow() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenReturn(List.of());
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<ResultSetExtractor<?>>any()))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(true);
                    when(rs.getInt(1)).thenReturn(0);
                    return ex.extractData(rs);
                });
        when(jdbc.update(anyString(), anyBoolean(), anyInt(), anyString(), anyString())).thenReturn(1);
        ReconciliationService svc = new ReconciliationService(jdbc, new ObjectMapper());
        var report = svc.runAndPersist("OPS");
        assertTrue(report.balanced());
        verify(jdbc).update(anyString(), eq(true), eq(0), eq("OPS"), anyString());
    }

    @Test
    void latestEmpty() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<ResultSetExtractor<?>>any()))
                .thenAnswer(inv -> {
                    ResultSetExtractor<?> ex = inv.getArgument(1);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    when(rs.next()).thenReturn(false);
                    return ex.extractData(rs);
                });
        ReconciliationService svc = new ReconciliationService(jdbc, new ObjectMapper());
        Map<String, Object> latest = svc.latest();
        assertEquals(false, latest.get("available"));
    }
}
