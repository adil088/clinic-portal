package com.medconnect.common.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Relays outbox rows to RabbitMQ. A row is marked published only after the broker confirms it (at-least-once). */
@Component
@RequiredArgsConstructor
public class OutboxPublisher {
    private static final int BATCH = 200;

    private record Row(long id, String routingKey, String payload) {}

    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publishPending() {
        List<Row> rows = jdbc.query("""
                SELECT id, routing_key, payload::text AS payload FROM outbox_event
                WHERE published = FALSE ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED
                """, (rs, i) -> new Row(rs.getLong("id"), rs.getString("routing_key"), rs.getString("payload")), BATCH);
        if (rows.isEmpty()) return;

        rabbit.invoke(channel -> {
            rows.forEach(r -> channel.send(Queues.EXCHANGE, r.routingKey(), toMessage(r)));
            channel.waitForConfirmsOrDie(10_000);
            return null;
        });
        jdbc.batchUpdate("UPDATE outbox_event SET published = TRUE WHERE id = ?", rows, rows.size(),
                (ps, r) -> ps.setLong(1, r.id()));
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void deleteOld() {
        jdbc.update("DELETE FROM outbox_event WHERE published AND created_at < now() - interval '7 days'");
    }

    private static Message toMessage(Row row) {
        return MessageBuilder.withBody(row.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json").setContentEncoding("UTF-8").build();
    }
}
