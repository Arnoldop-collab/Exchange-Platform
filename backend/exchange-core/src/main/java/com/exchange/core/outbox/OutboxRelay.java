package com.exchange.core.outbox;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls unpublished outbox rows and publishes in-process (at-least-once).
 * Consumers must be idempotent via inbox_events.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public OutboxRelay(JdbcTemplate jdbc, ObjectMapper objectMapper, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @Scheduled(fixedDelayString = "${exchange.outbox.poll-ms:200}")
    @Transactional
    public void publishBatch() {
        List<OutboxRow> rows = jdbc.query(
                """
                SELECT id, event_id, aggregate_type, aggregate_id, event_type, payload::text AS payload
                FROM outbox_events
                WHERE published_at IS NULL
                ORDER BY id
                LIMIT 100
                FOR UPDATE SKIP LOCKED
                """,
                (rs, i) -> mapRow(rs));
        for (OutboxRow row : rows) {
            try {
                Map<String, Object> payload = objectMapper.readValue(row.payload(), new TypeReference<>() {});
                events.publishEvent(new OutboxEventMessage(
                        row.eventId(), row.aggregateType(), row.aggregateId(), row.eventType(), payload));
                jdbc.update("UPDATE outbox_events SET published_at = NOW() WHERE id = ?", row.id());
            } catch (Exception e) {
                log.error("Outbox publish failed id={} eventId={}", row.id(), row.eventId(), e);
                // leave unpublished for retry
                break;
            }
        }
    }

    private OutboxRow mapRow(ResultSet rs) throws java.sql.SQLException {
        return new OutboxRow(
                rs.getLong("id"),
                UUID.fromString(rs.getString("event_id")),
                rs.getString("aggregate_type"),
                rs.getString("aggregate_id"),
                rs.getString("event_type"),
                rs.getString("payload"));
    }

    private record OutboxRow(
            long id, UUID eventId, String aggregateType, String aggregateId, String eventType, String payload) {}
}
