package com.medconnect.common.mail;

import com.medconnect.common.config.AppProperties;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {
    public record Attachment(String fileName, byte[] content) {}

    private final JavaMailSender mailSender;
    private final AppProperties props;

    public void send(String to, String subject, String text, Attachment attachment) {
        try {
            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, attachment != null, "UTF-8");
            helper.setFrom(props.messaging().emailFrom());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            if (attachment != null) {
                helper.addAttachment(attachment.fileName(), new ByteArrayResource(attachment.content()));
            }
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new IllegalArgumentException("Could not build the email", e);
        }
    }

    @Async
    public void sendAsync(String to, String subject, String text) {
        try {
            send(to, subject, text, null);
        } catch (MailException | IllegalArgumentException e) {
            log.error("Sending '{}' email failed: {}", subject, e.getClass().getSimpleName());
        }
    }
}
