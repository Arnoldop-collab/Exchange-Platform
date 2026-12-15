package com.exchange.core.outbox;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InboxService {

    private final JdbcTemplate jdbc;

    public InboxService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return true if this is the first time the consumer sees the event */
    @Transactional
    public boolean claim(String consumerName, UUID eventId) {
        int inserted = jdbc.update(
                """
                INSERT INTO inbox_events (consumer_name, event_id)
                VALUES (?, ?::uuid)
                ON CONFLICT DO NOTHING
                """,
                consumerName,
                eventId.toString());
        return inserted == 1;
    }
}
