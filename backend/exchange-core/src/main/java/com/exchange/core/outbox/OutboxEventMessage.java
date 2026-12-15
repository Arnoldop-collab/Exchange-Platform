package com.exchange.core.outbox;

import java.util.Map;
import java.util.UUID;

/** In-process delivery of a published outbox row (LOCAL relay; Kafka optional later). */
public record OutboxEventMessage(
        UUID eventId, String aggregateType, String aggregateId, String eventType, Map<String, Object> payload) {}
