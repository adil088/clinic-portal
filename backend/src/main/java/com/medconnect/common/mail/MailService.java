package com.medconnect.common.mail;

import org.springframework.util.StringUtils;
import java.io.UnsupportedEncodingException;
import jakarta.mail.internet.InternetAddress;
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

    /** Shown as the sender's name; answers go to replyTo, which may be null. The address stays the portal's own. */
    public record Sender(String name, String replyTo) {}

    private final JavaMailSender mailSender;
    private final AppProperties props;

    public void send(String to, String subject, String text, Attachment attachment, Sender sender) {
        try {
            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, attachment != null, "UTF-8");
            var from = new InternetAddress(props.messaging().emailFrom());
            if (sender != null) {
                from.setPersonal(sender.name(), "UTF-8");
                if (StringUtils.hasText(sender.replyTo())) helper.setReplyTo(sender.replyTo());
            }
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            if (attachment != null) {
                helper.addAttachment(attachment.fileName(), new ByteArrayResource(attachment.content()));
            }
            mailSender.send(message);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalArgumentException("Could not build the email", e);
        }
    }

    @Async
    public void sendAsync(String to, String subject, String text) {
        try {
            send(to, subject, text, null, null);
        } catch (MailException | IllegalArgumentException e) {
            log.error("Sending '{}' email failed: {}", subject, e.getClass().getSimpleName());
        }
    }
}
