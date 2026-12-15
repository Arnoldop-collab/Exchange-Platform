package com.exchange.core.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public OutboxService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public UUID enqueue(String aggregateType, String aggregateId, String eventType, Map<String, Object> payload) {
        UUID eventId = UUID.randomUUID();
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
        jdbc.update(
                """
                INSERT INTO outbox_events (event_id, aggregate_type, aggregate_id, event_type, payload)
                VALUES (?::uuid, ?, ?, ?, ?::jsonb)
                """,
                eventId.toString(),
                aggregateType,
                aggregateId,
                eventType,
                json);
        return eventId;
    }
}
