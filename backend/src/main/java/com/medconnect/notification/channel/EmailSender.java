package com.medconnect.notification.channel;

import com.medconnect.common.mail.MailService;
import com.medconnect.common.storage.StorageService;
import com.medconnect.notification.Channel;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class EmailSender implements MessageChannelSender {
    private final MailService mail;
    private final StorageService storage;

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public SendResult send(OutboundMessage m) {
        var attachment = m.documentKey() == null ? null
                : new MailService.Attachment(m.documentFileName(), storage.get(m.documentKey()));
        try {
            mail.send(m.to(), m.subject(), m.text(), attachment, m.mailSender());
            return SendResult.ok("mail-" + UUID.randomUUID());
        } catch (MailException e) {
            return SendResult.retry("SMTP_ERROR", e.getClass().getSimpleName());
        }
    }
}
