package com.medconnect.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medconnect.common.config.AppProperties;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Configuration
public class RabbitConfig {
    @Bean
    Jackson2JsonMessageConverter messageConverter(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }

    @Bean
    Declarables topology(AppProperties props) {
        var exchange = new DirectExchange(Queues.EXCHANGE);
        var deadLetters = new DirectExchange(Queues.DEAD_LETTER_EXCHANGE);
        List<Declarable> all = new ArrayList<>(List.of(exchange, deadLetters));

        for (String name : List.of(Queues.VISIT_COMPLETED, Queues.NOTIFICATION, Queues.REMINDER_DUE,
                Queues.REPORT_GENERATE, Queues.WHATSAPP_WEBHOOK)) {
            Queue queue = QueueBuilder.durable(name)
                    .deadLetterExchange(Queues.DEAD_LETTER_EXCHANGE).deadLetterRoutingKey(name).build();
            Queue dlq = QueueBuilder.durable(Queues.deadLetter(name)).build();
            all.addAll(List.of(queue, dlq,
                    BindingBuilder.bind(queue).to(exchange).with(name),
                    BindingBuilder.bind(dlq).to(deadLetters).with(name)));
        }

        List<Duration> delays = props.messaging().retryDelays();
        for (int n = 1; n <= delays.size(); n++) {
            String name = Queues.notificationRetry(n);
            Queue retry = QueueBuilder.durable(name).ttl((int) delays.get(n - 1).toMillis())
                    .deadLetterExchange(Queues.EXCHANGE).deadLetterRoutingKey(Queues.NOTIFICATION).build();
            all.addAll(List.of(retry, BindingBuilder.bind(retry).to(exchange).with(name)));
        }
        return new Declarables(all);
    }
}
