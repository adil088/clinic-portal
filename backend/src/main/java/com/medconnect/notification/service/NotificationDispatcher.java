package com.medconnect.notification.service;

import org.springframework.util.StringUtils;
import java.util.stream.Stream;
import com.medconnect.common.mail.MailService;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.common.config.AppProperties;
import com.medconnect.common.messaging.Queues;
import com.medconnect.common.storage.StorageService;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.notification.Channel;
import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.NotificationStatusChanged;
import com.medconnect.notification.channel.MessageChannelSender;
import com.medconnect.notification.channel.OutboundMessage;
import com.medconnect.notification.channel.SendResult;
import com.medconnect.notification.entity.MessageTemplate;
import com.medconnect.notification.entity.Notification;
import com.medconnect.notification.entity.NotificationPayload;
import com.medconnect.notification.repository.MessageTemplateRepository;
import com.medconnect.notification.repository.NotificationRepository;
import com.medconnect.patient.entity.Patient;
import com.medconnect.patient.service.PatientService;
import com.medconnect.tenant.service.ClinicSettingService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Claims a notification, sends it with no transaction open, then stores the outcome. If the app dies
 * after the provider accepted a message but before that is stored, the message goes out twice: the
 * provider offers no idempotency key, and a duplicate is better than a lost prescription.
 */
@Slf4j
@Component
public class NotificationDispatcher {
    private static final Duration STUCK_AFTER = Duration.ofMinutes(10);
    private static final Duration SMS_LINK_TTL = Duration.ofHours(24);

    private record Claim(Channel channel, OutboundMessage message) {}

    private final NotificationRepository notifications;
    private final MessageTemplateRepository templates;
    private final NotificationService notificationService;
    private final ClinicSettingService settingService;
    private final PatientService patientService;
    private final ClinicService clinicService;
    private final StorageService storage;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final MeterRegistry metrics;
    private final Clock clock;
    private final int maxRetries;
    private final Map<Channel, MessageChannelSender> senders;

    public NotificationDispatcher(NotificationRepository notifications, MessageTemplateRepository templates,
                                  NotificationService notificationService, ClinicSettingService settingService,
                                  PatientService patientService, ClinicService clinicService,
                                  StorageService storage,
                                  ApplicationEventPublisher events, TransactionTemplate tx,
                                  MeterRegistry metrics, Clock clock, AppProperties props,
                                  List<MessageChannelSender> senders) {
        this.notifications = notifications;
        this.templates = templates;
        this.notificationService = notificationService;
        this.settingService = settingService;
        this.patientService = patientService;
        this.clinicService = clinicService;
        this.storage = storage;
        this.events = events;
        this.tx = tx;
        this.metrics = metrics;
        this.clock = clock;
        this.maxRetries = props.messaging().retryDelays().size();
        this.senders = senders.stream().collect(Collectors.toMap(MessageChannelSender::channel, Function.identity()));
    }

    @RabbitListener(queues = Queues.NOTIFICATION)
    public void onMessage(NotificationDispatchEvent event) {
        TenantContext.run(event.clinicId(), () -> dispatch(event.notificationId()));
    }

    private void dispatch(UUID id) {
        Claim claim = tx.execute(s -> claim(id));
        if (claim == null) return;   // already sent, or claimed by another worker
        SendResult result;
        try {
            result = senders.get(claim.channel()).send(claim.message());
        } catch (RuntimeException e) {
            log.error("Sending notification {} failed unexpectedly", id, e);
            result = SendResult.retry("UNEXPECTED_ERROR", e.getClass().getSimpleName());
        }
        SendResult outcome = result;
        tx.executeWithoutResult(s -> complete(id, outcome));
    }

    private Claim claim(UUID id) {
        Notification n = notifications.lockById(id).orElse(null);
        if (n == null || n.getStatus() != NotificationStatus.PENDING) return null;
        String skip = notificationService.skipReason(n);
        if (skip != null) {
            n.setErrorCode(skip);
            changeStatus(n, NotificationStatus.SKIPPED);
            notificationService.fallBackToSms(n);
            return null;
        }
        boolean email = n.getChannel() == Channel.EMAIL;
        // emails are written in English only so far
        MessageTemplate template = templates.findByCodeAndLanguage(n.getTemplateCode(), email ? "en" : n.getLanguage())
                .or(() -> templates.findByCodeAndLanguage(n.getTemplateCode(), "en"))
                .orElseThrow(() -> new IllegalStateException("No template " + n.getTemplateCode()));
        if (n.getPatientId() != null) useCurrentDetails(n);
        n.setStatus(NotificationStatus.SENDING);
        n.setAttempts(n.getAttempts() + 1);
        n.setLastAttemptAt(clock.instant());

        var payload = n.getPayload();
        Clinic clinic = clinicService.get(n.getClinicId());
        String text = render(email && template.getEmailBody() != null ? template.getEmailBody() : template.getBody(),
                payload.params());
        if (email && n.getPatientId() != null) text += signature(clinic);
        if (n.getChannel() == Channel.SMS && payload.documentKey() != null) {
            text += " " + storage.presignedUrl(payload.documentKey(), SMS_LINK_TTL);
        }
        return new Claim(n.getChannel(), new OutboundMessage(n.getRecipient(), template.getProviderTemplate(),
                template.getLanguage(), payload.params(), template.getSubject(), text, payload.documentKey(),
                payload.documentFileName(), settingService.get(n.getClinicId()).getWhatsappPhoneNumberId(),
                n.getPatientId() == null ? null : new MailService.Sender(clinic.getName(), clinic.getEmail())));
    }

    /** Who writes, how to reach them, and how to end the emails: nobody reads answers to the portal's own address. */
    private static String signature(Clinic clinic) {
        String contact = Stream.of(clinic.getName(), clinic.getPhone(), clinic.getEmail()).filter(StringUtils::hasText)
                .collect(Collectors.joining("\n"));
        return "\n\n" + contact + "\n\n--\nYou get this email because you agreed to it at the clinic. "
                + "To stop these emails, tell the clinic. If you are not the person named above, please delete it.";
    }

    /** A corrected number or name must also reach retries and messages that are sent again. */
    private void useCurrentDetails(Notification n) {
        Patient patient = patientService.getLink(n.getPatientId()).getPatient();
        n.setRecipient(n.getChannel() == Channel.EMAIL ? patient.getEmail() : patient.getPhone());
        var payload = n.getPayload();
        List<String> params = new ArrayList<>(payload.params());
        params.set(0, patient.getFullName());   // {1} in every template for patients
        n.setPayload(new NotificationPayload(params, payload.documentKey(), payload.documentFileName()));
    }

    private void complete(UUID id, SendResult result) {
        Notification n = notifications.lockById(id).orElseThrow();
        if (n.getStatus() != NotificationStatus.SENDING) return;
        if (result.sent()) {
            n.setProviderMessageId(result.providerMessageId());
            n.setSentAt(clock.instant());
            n.setErrorCode(null);
            n.setErrorMessage(null);
            changeStatus(n, NotificationStatus.SENT);
            return;
        }
        n.setErrorCode(truncate(result.errorCode(), 50));
        n.setErrorMessage(truncate(result.errorMessage(), 500));
        if (result.retryable() && n.getAttempts() <= maxRetries) {
            n.setStatus(NotificationStatus.PENDING);
            notificationService.queue(n, Queues.notificationRetry(n.getAttempts()));
        } else {
            changeStatus(n, NotificationStatus.FAILED);
            notificationService.fallBackToSms(n);
        }
    }

    private void changeStatus(Notification n, NotificationStatus status) {
        n.setStatus(status);
        metrics.counter("notifications", "channel", n.getChannel().name(), "status", status.name()).increment();
        events.publishEvent(new NotificationStatusChanged(n.getReferenceType(), n.getReferenceId(), status,
                n.getErrorCode()));
    }

    @Scheduled(cron = "30 * * * * *")
    @SchedulerLock(name = "recoverStuckNotifications")
    @Transactional
    public void recoverStuck() {
        notifications.lockStuck(clock.instant().minus(STUCK_AFTER)).forEach(n -> {
            n.setStatus(NotificationStatus.PENDING);
            notificationService.queue(n, Queues.NOTIFICATION);
        });
    }

    static String render(String body, List<String> params) {
        // single pass, so a "{2}" inside a patient-supplied value is not expanded
        return java.util.regex.Pattern.compile("\\{(\\d+)}").matcher(body).replaceAll(m -> {
            int index = Integer.parseInt(m.group(1)) - 1;
            return java.util.regex.Matcher.quoteReplacement(index < params.size() ? params.get(index) : "");
        });
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
