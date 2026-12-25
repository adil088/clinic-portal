package com.medconnect.notification.service;

import com.medconnect.patient.entity.Patient;
import com.medconnect.patient.service.PatientService;
import java.util.Objects;
import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.messaging.OutboxService;
import com.medconnect.common.messaging.Queues;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.notification.Channel;
import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.NotificationStatusChanged;
import com.medconnect.notification.channel.MessageChannelSender;
import com.medconnect.notification.dto.NotificationResponse;
import com.medconnect.notification.entity.Notification;
import com.medconnect.notification.entity.NotificationPayload;
import com.medconnect.notification.repository.NotificationRepository;
import com.medconnect.patient.service.ConsentService;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.tenant.service.ClinicSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Creates notification rows and queues them; NotificationDispatcher does the sending. */
@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository notifications;
    private final ConsentService consentService;
    private final PatientService patientService;
    private final ClinicService clinicService;
    private final ClinicSettingService settingService;
    private final OutboxService outbox;
    private final ApplicationEventPublisher events;
    private final List<MessageChannelSender> senders;

    /** Safe to call again with the same idempotency key: the first notification is returned. */
    @Transactional
    public NotificationResponse enqueue(NotificationRequest req) {
        notifications.lockKey(req.idempotencyKey());
        Notification n = notifications.findByIdempotencyKey(req.idempotencyKey()).orElse(null);
        if (n == null) n = create(req);
        else if (isUnsent(n)) retry(n);   // the key only stops a second copy, and there is no first one
        return NotificationResponse.of(n);
    }

    private Notification create(NotificationRequest req) {
        UUID clinicId = TenantContext.requireClinicId();
        Notification n = new Notification();
        n.setClinicId(clinicId);
        n.setPatientId(req.patientId());
        n.setVisitId(req.visitId());
        n.setRecipient(req.recipient());
        n.setChannel(req.channel());
        if (req.channel() == null) usePatientChannel(n);
        n.setTemplateCode(req.template());
        n.setLanguage(settingService.get(clinicId).getDefaultLanguage());
        n.setPayload(new NotificationPayload(req.params(), req.documentKey(), req.documentFileName()));
        n.setReferenceType(req.referenceType());
        n.setReferenceId(req.referenceId());
        n.setIdempotencyKey(req.idempotencyKey());
        n.setStatus(NotificationStatus.PENDING);
        notifications.saveAndFlush(n);
        queueOrSkip(n);
        return n;
    }

    /** Admin's "Resend" button for a failed or skipped message. */
    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "NOTIFICATION", id = "#id")
    public NotificationResponse resend(UUID id) {
        Notification n = notifications.lockById(id).orElseThrow(() -> BusinessException.notFound("Notification"));
        if (!isUnsent(n)) throw BusinessException.conflict("Only failed or skipped messages can be resent");
        retry(n);
        return NotificationResponse.of(n);
    }

    private static boolean isUnsent(Notification n) {
        return n.getStatus() == NotificationStatus.FAILED || n.getStatus() == NotificationStatus.SKIPPED;
    }

    private void retry(Notification n) {
        // the clinic may have changed to another channel since
        if (n.getPatientId() != null && n.getChannel() != Channel.SMS) usePatientChannel(n);
        n.setStatus(NotificationStatus.PENDING);
        n.setAttempts(0);
        n.setProviderMessageId(null);
        n.setErrorCode(null);
        n.setErrorMessage(null);
        queueOrSkip(n);
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(NotificationStatus status, Pageable pageable) {
        List<NotificationStatus> statuses = status != null ? List.of(status) : Arrays.asList(NotificationStatus.values());
        return notifications.list(TenantContext.requireClinicId(), statuses, pageable).map(NotificationResponse::of);
    }

    @Transactional(readOnly = true)
    public boolean canMessage(UUID clinicId, UUID patientId) {
        var setting = settingService.get(clinicId);
        return setting.isMessagesEnabled() && consentService.isGranted(patientId, clinicId, setting.getPatientChannel())
                && address(patientId, setting.getPatientChannel()) != null;
    }

    private void usePatientChannel(Notification n) {
        n.setChannel(settingService.get(n.getClinicId()).getPatientChannel());
        n.setRecipient(Objects.requireNonNullElse(address(n.getPatientId(), n.getChannel()), ""));
    }

    /** Null if the patient has none for this channel. */
    String address(UUID patientId, Channel channel) {
        Patient patient = patientService.getLink(patientId).getPatient();
        return channel == Channel.EMAIL ? patient.getEmail() : patient.getPhone();
    }

    /** Sends the same message by SMS if the clinic allows it. SMS needs its own consent. */
    @Transactional
    public void fallBackToSms(Notification n) {
        if (n.getChannel() != Channel.WHATSAPP || n.getPatientId() == null
                || !settingService.get(n.getClinicId()).isSmsFallbackEnabled()) return;
        TenantContext.run(n.getClinicId(), () -> enqueue(new NotificationRequest(n.getPatientId(), n.getVisitId(),
                address(n.getPatientId(), Channel.SMS), Channel.SMS, n.getTemplateCode(), n.getPayload().params(),
                n.getPayload().documentKey(), n.getPayload().documentFileName(), n.getReferenceType(),
                n.getReferenceId(), n.getIdempotencyKey() + ":SMS")));
    }

    void queue(Notification n, String routingKey) {
        outbox.record("NOTIFICATION", n.getId(), routingKey,
                new NotificationDispatchEvent(n.getId(), n.getClinicId()));
    }

    private void queueOrSkip(Notification n) {
        String reason = skipReason(n);
        if (reason == null) {
            queue(n, Queues.NOTIFICATION);
            return;
        }
        n.setStatus(NotificationStatus.SKIPPED);
        n.setErrorCode(reason);
        events.publishEvent(new NotificationStatusChanged(n.getReferenceType(), n.getReferenceId(),
                NotificationStatus.SKIPPED, reason));
        fallBackToSms(n);
    }

    /** Also checked right before sending, because a STOP can arrive while the message is queued. */
    String skipReason(Notification n) {
        if (!clinicService.isActive(n.getClinicId())) return "CLINIC_SUSPENDED";
        // a doctor's own report by email is not a message of the clinic to its patients
        boolean switchable = n.getChannel() == Channel.WHATSAPP || n.getChannel() == Channel.EMAIL && n.getPatientId() != null;
        if (switchable && !settingService.get(n.getClinicId()).isMessagesEnabled()) {
            return "CHANNEL_DISABLED";
        }
        if (senders.stream().noneMatch(s -> s.channel() == n.getChannel())) return "CHANNEL_UNAVAILABLE";
        if (n.getPatientId() != null && !consentService.isGranted(n.getPatientId(), n.getClinicId(), n.getChannel())) {
            return "NO_CONSENT";
        }
        if (n.getPatientId() != null && address(n.getPatientId(), n.getChannel()) == null) return "NO_ADDRESS";
        return null;
    }
}
