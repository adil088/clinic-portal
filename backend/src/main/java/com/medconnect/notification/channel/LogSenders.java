package com.medconnect.notification.channel;

import com.medconnect.common.util.PhoneUtil;
import com.medconnect.notification.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

/** Development only: pretends to send WhatsApp and SMS messages. */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "app.messaging.provider", havingValue = "log")
public class LogSenders {
    @Bean
    MessageChannelSender logWhatsAppSender() {
        return new LogSender(Channel.WHATSAPP);
    }

    @Bean
    MessageChannelSender logSmsSender() {
        return new LogSender(Channel.SMS);
    }

    private record LogSender(Channel channel) implements MessageChannelSender {
        @Override
        public SendResult send(OutboundMessage m) {
            log.info("[{} not really sent] to={} template={} document={}", channel, PhoneUtil.mask(m.to()),
                    m.providerTemplate(), m.documentKey());
            return SendResult.ok("log-" + UUID.randomUUID());
        }
    }
}
