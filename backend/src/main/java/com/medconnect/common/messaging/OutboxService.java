package com.medconnect.common.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * The only way to put work on a queue: the event is stored in the caller's transaction, so it can
 * neither be lost nor sent for a rolled-back change.
 */
@Service
@RequiredArgsConstructor
public class OutboxService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String aggregateType, UUID aggregateId, String routingKey, Object event) {
        try {
            jdbc.update("""
                    INSERT INTO outbox_event (aggregate_type, aggregate_id, routing_key, payload)
                    VALUES (?, ?, ?, ?::jsonb)
                    """, aggregateType, aggregateId, routingKey, mapper.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Event cannot be serialised", e);
        }
    }
}
