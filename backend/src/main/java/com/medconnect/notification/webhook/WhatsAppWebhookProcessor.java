package com.medconnect.notification.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medconnect.common.messaging.Queues;
import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.NotificationStatusChanged;
import com.medconnect.notification.PatientReplied;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.entity.Notification;
import com.medconnect.notification.repository.NotificationRepository;
import com.medconnect.notification.service.NotificationService;
import com.medconnect.patient.service.ConsentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Works across clinics (no tenant context); each status and reply gets its own transaction and is repeatable. */
@Slf4j
@Component
@RequiredArgsConstructor
public class WhatsAppWebhookProcessor {
    private static final Set<String> STOP = Set.of("stop", "unsubscribe", "बंद करें", "बंद");
    private static final Set<String> CONFIRM = Set.of("1", "confirm", "yes", "पुष्टि करें");
    private static final Set<String> RESCHEDULE = Set.of("2", "reschedule", "समय बदलें");

    private final ObjectMapper mapper;
    private final NotificationRepository notifications;
    private final NotificationService notificationService;
    private final ConsentService consentService;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    @RabbitListener(queues = Queues.WHATSAPP_WEBHOOK)
    public void process(Message message) throws IOException {
        JsonNode root = mapper.readTree(message.getBody());
        int unknown = 0;
        for (JsonNode entry : root.path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                JsonNode value = change.path("value");
                for (JsonNode reply : value.path("messages")) {
                    tx.executeWithoutResult(s -> handleReply(reply));
                }
                for (JsonNode status : value.path("statuses")) {
                    if (!Boolean.TRUE.equals(tx.execute(s -> handleStatus(status)))) unknown++;
                }
            }
        }
        // "delivered" can overtake the commit that stores the message id: let the listener retry
        if (unknown > 0) throw new IllegalStateException(unknown + " statuses for unknown message ids");
    }

    private boolean handleStatus(JsonNode node) {
        NotificationStatus status = switch (node.path("status").asText()) {
            case "sent" -> NotificationStatus.SENT;
            case "delivered" -> NotificationStatus.DELIVERED;
            case "read" -> NotificationStatus.READ;
            case "failed" -> NotificationStatus.FAILED;
            default -> null;
        };
        if (status == null) return true;
        Notification n = notifications.lockByProviderMessageId(node.path("id").asText()).orElse(null);
        if (n == null) return false;

        Instant at = Instant.ofEpochSecond(node.path("timestamp").asLong(Instant.now().getEpochSecond()));
        // statuses can arrive late or out of order, so they only ever move forward
        boolean forward = switch (status) {
            case DELIVERED -> n.getStatus() == NotificationStatus.SENT;
            case READ -> n.getStatus() == NotificationStatus.SENT || n.getStatus() == NotificationStatus.DELIVERED;
            case FAILED -> n.getStatus() == NotificationStatus.SENT;
            default -> false;
        };
        if (!forward) return true;
        n.setStatus(status);
        if (n.getDeliveredAt() == null && status != NotificationStatus.FAILED) n.setDeliveredAt(at);
        if (status == NotificationStatus.READ) n.setReadAt(at);
        if (status == NotificationStatus.FAILED) {
            JsonNode error = node.path("errors").path(0);
            n.setErrorCode(error.path("code").asText("UNKNOWN"));
            String title = error.path("title").asText("");
            n.setErrorMessage(title.substring(0, Math.min(title.length(), 500)));
        }
        events.publishEvent(new NotificationStatusChanged(n.getReferenceType(), n.getReferenceId(), status,
                n.getErrorCode()));
        if (status == NotificationStatus.FAILED) notificationService.fallBackToSms(n);
        return true;
    }

    private void handleReply(JsonNode node) {
        String phone = "+" + node.path("from").asText();
        String text = switch (node.path("type").asText()) {
            case "text" -> node.path("text").path("body").asText();
            case "button" -> node.path("button").path("text").asText();
            case "interactive" -> node.path("interactive").path("button_reply").path("title").asText();
            default -> "";
        };
        String answer = text.trim().toLowerCase(Locale.ROOT);
        if (STOP.contains(answer)) {
            consentService.optOut(phone);
        } else if (CONFIRM.contains(answer) || RESCHEDULE.contains(answer)) {
            events.publishEvent(new PatientReplied(phone, repliedReminder(node, phone),
                    CONFIRM.contains(answer) ? PatientReplied.Reply.CONFIRM : PatientReplied.Reply.RESCHEDULE));
        } else {
            log.debug("Ignored a WhatsApp reply of type {}", node.path("type").asText());
        }
    }

    private UUID repliedReminder(JsonNode node, String phone) {
        String wamid = node.path("context").path("id").asText("");
        if (wamid.isEmpty()) return null;
        return notifications.findByProviderMessageId(wamid)
                .filter(n -> n.getReferenceType() == ReferenceType.REMINDER && phone.equals(n.getRecipient()))
                .map(Notification::getReferenceId).orElse(null);
    }
}
