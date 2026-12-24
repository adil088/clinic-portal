package com.medconnect.reminder;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.messaging.Queues;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.common.util.DateUtil;
import com.medconnect.notification.Channel;
import com.medconnect.notification.NotificationStatusChanged;
import com.medconnect.notification.PatientReplied;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.TemplateCode;
import com.medconnect.notification.service.NotificationRequest;
import com.medconnect.notification.service.NotificationService;
import com.medconnect.prescription.entity.Prescription;
import com.medconnect.prescription.service.PrescriptionService;
import com.medconnect.reminder.ReminderDtos.Action;
import com.medconnect.reminder.ReminderDtos.ReminderChangeRequest;
import com.medconnect.reminder.ReminderDtos.ReminderResponse;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.tenant.service.ClinicSettingService;
import com.medconnect.visit.entity.Visit;
import com.medconnect.visit.entity.VisitStatus;
import com.medconnect.visit.service.VisitReader;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReminderService {
    private static final Set<ReminderStatus> OPEN = EnumSet.of(ReminderStatus.PENDING, ReminderStatus.QUEUED);
    /** States in which the patient has the message and may still answer or change the answer. */
    private static final Set<ReminderStatus> ANSWERABLE = EnumSet.of(ReminderStatus.SENT, ReminderStatus.CONFIRMED,
            ReminderStatus.RESCHEDULE_REQUESTED);
    private static final Duration REPLY_WINDOW = Duration.ofDays(7);

    private final ReminderRepository reminders;
    private final ReminderPolicy policy;
    private final VisitReader visitReader;
    private final PrescriptionService prescriptionService;
    private final NotificationService notificationService;
    private final ClinicService clinicService;
    private final ClinicSettingService settingService;
    private final Clock clock;

    /** Creates the follow-up reminder of a visit. Does nothing if it exists or is no longer needed. */
    @Transactional
    public void scheduleFollowUp(UUID visitId) {
        Visit visit = visitReader.lock(visitId);
        Prescription rx = prescriptionService.findCurrent(visitId).orElse(null);
        LocalDate dueDate = dueDate(visit, rx);
        if (dueDate == null || visit.getStatus() != VisitStatus.COMPLETED || visitReader.hasLaterVisit(visit)) return;

        boolean exists = ofVisit(visit).stream().anyMatch(r -> OPEN.contains(r.getStatus())
                || dueDate.equals(r.getDueDate()));   // even a cancelled one: staff decided against it
        if (exists) return;
        plan(visit, dueDate).ifPresent(at -> {
            Reminder r = new Reminder();
            r.setClinicId(visit.getClinicId());
            r.setPatientId(visit.getPatient().getId());
            r.setDoctorId(visit.getDoctor().getId());
            r.setVisitId(visitId);
            r.setPrescriptionId(rx == null ? null : rx.getId());
            r.setType(ReminderType.FOLLOW_UP_VISIT);
            r.setDueDate(dueDate);
            r.setScheduledAt(at);
            r.setStatus(ReminderStatus.PENDING);
            reminders.save(r);
        });
    }

    /** When the reminder will go out, for the response to the doctor's save. */
    @Transactional(readOnly = true)
    public Optional<OffsetDateTime> preview(Visit visit, Prescription rx) {
        LocalDate dueDate = dueDate(visit, rx);
        if (dueDate == null) return Optional.empty();
        Optional<Instant> existing = ofVisit(visit).stream()
                .filter(r -> OPEN.contains(r.getStatus()) && dueDate.equals(r.getDueDate()))
                .map(Reminder::getScheduledAt).findFirst();
        return existing.or(() -> plan(visit, dueDate))
                .map(at -> at.atZone(clinicService.get(visit.getClinicId()).zone()).toOffsetDateTime());
    }

    @Transactional
    public void cancelBecausePatientReturned(UUID patientId, UUID doctorId) {
        reminders.cancelOpen(TenantContext.requireClinicId(), patientId, doctorId, "PATIENT_RETURNED");
    }

    /** After an edit: drops the open reminder if its date no longer matches the visit. */
    @Transactional
    public void cancelOutdated(Visit visit, Prescription rx) {
        LocalDate dueDate = dueDate(visit, rx);
        ofVisit(visit).stream()
                .filter(r -> OPEN.contains(r.getStatus()) && !r.getDueDate().equals(dueDate))
                .forEach(r -> cancel(r, "VISIT_EDITED"));
        reminders.flush();
    }

    @Transactional(readOnly = true)
    @Audited(action = AuditAction.VIEW, entity = "REMINDER_LIST")
    public Page<ReminderResponse> list(ReminderStatus status, LocalDate from, LocalDate to, Pageable pageable) {
        UUID clinicId = TenantContext.requireClinicId();
        var zone = clinicService.get(clinicId).zone();
        LocalDate start = from != null ? from : LocalDate.of(2000, 1, 1);
        LocalDate end = to != null ? to : LocalDate.of(2999, 12, 31);
        return reminders.list(clinicId, status != null ? Set.of(status) : EnumSet.allOf(ReminderStatus.class),
                start.atStartOfDay(zone).toInstant(), end.plusDays(1).atStartOfDay(zone).toInstant(), pageable);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "REMINDER", id = "#id")
    public ReminderResponse change(UUID id, ReminderChangeRequest req) {
        UUID clinicId = TenantContext.requireClinicId();
        Reminder r = reminders.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> BusinessException.notFound("Reminder"));
        if (r.getStatus() == ReminderStatus.QUEUED) {
            throw BusinessException.conflict("This reminder is being sent right now");
        }
        if (req.action() == Action.CANCEL) {
            if (r.getStatus() != ReminderStatus.PENDING && r.getStatus() != ReminderStatus.RESCHEDULE_REQUESTED) {
                throw BusinessException.conflict("This reminder is already " + r.getStatus());
            }
            cancel(r, "CANCELLED_BY_DOCTOR");
        } else {
            if (req.scheduledAt() == null || !req.scheduledAt().isAfter(clock.instant())) {
                throw BusinessException.badRequest("Give a new time in the future");
            }
            if (req.scheduledAt().isAfter(clock.instant().plus(Duration.ofDays(730)))) {
                throw BusinessException.badRequest("The new time must be within two years");
            }
            r.setStatus(ReminderStatus.PENDING);
            r.setCancelReason(null);
            r.setSentAt(null);
            r.setScheduledAt(req.scheduledAt());
        }
        reminders.flush();
        return reminders.response(id, clinicId);
    }

    @RabbitListener(queues = Queues.REMINDER_DUE)
    @Transactional
    public void onDue(ReminderDueEvent event) {
        TenantContext.run(event.clinicId(), () -> reminders.findByIdAndClinicId(event.reminderId(), event.clinicId())
                .filter(r -> r.getStatus() == ReminderStatus.QUEUED).ifPresent(this::send));
    }

    private void send(Reminder r) {
        Visit visit = visitReader.get(r.getVisitId());
        if (visit.getStatus() != VisitStatus.COMPLETED) {
            cancel(r, "VISIT_CANCELLED");
            return;
        }
        // after an outage the backlog must not go out at night
        Clinic clinic = clinicService.get(r.getClinicId());
        Instant now = clock.instant();
        Instant allowed = policy.outsideQuietHours(now, settingService.get(r.getClinicId()), clinic.zone());
        if (allowed.isAfter(now)) {
            r.setStatus(ReminderStatus.PENDING);
            r.setScheduledAt(allowed);
            return;
        }
        TemplateCode template = r.getDueDate().equals(visit.getFollowUpDate())
                ? TemplateCode.FOLLOW_UP_VISIT : TemplateCode.FOLLOW_UP_REMINDER;
        notificationService.enqueue(new NotificationRequest(r.getPatientId(), r.getVisitId(),
                visit.getPatient().getPhone(), Channel.WHATSAPP, template,
                List.of(visit.getPatient().getFullName(), visit.getDoctor().displayName(),
                        DateUtil.display(r.getDueDate()), clinic.getName()),
                null, null, ReferenceType.REMINDER, r.getId(),
                // the time is part of the key, so a rescheduled reminder is a new message
                "REMINDER:" + r.getId() + ":" + r.getScheduledAt().getEpochSecond()));
    }

    @EventListener
    @Transactional
    public void onNotificationStatus(NotificationStatusChanged event) {
        if (event.referenceType() != ReferenceType.REMINDER) return;
        reminders.findById(event.referenceId()).ifPresent(r -> {
            switch (event.status()) {
                // FAILED to SENT happens when the SMS fallback or a manual resend works
                case SENT -> {
                    if (r.getStatus() == ReminderStatus.QUEUED || r.getStatus() == ReminderStatus.FAILED) {
                        r.setStatus(ReminderStatus.SENT);
                        r.setSentAt(clock.instant());
                        r.setCancelReason(null);
                    }
                }
                case FAILED, SKIPPED -> {
                    if (r.getStatus() == ReminderStatus.QUEUED || r.getStatus() == ReminderStatus.SENT) {
                        r.setStatus(ReminderStatus.FAILED);
                        r.setCancelReason(event.errorCode());
                    }
                }
                default -> { }
            }
        });
    }

    /** "1" confirms; "2" shows up in the staff's list as RESCHEDULE_REQUESTED. */
    @EventListener
    @Transactional
    public void onPatientReply(PatientReplied reply) {
        Optional<Reminder> target = reply.reminderId() != null ? reminders.findById(reply.reminderId())
                : reminders.findRecentlySent(reply.phone(), clock.instant().minus(REPLY_WINDOW), ANSWERABLE,
                        PageRequest.of(0, 1)).stream().findFirst();
        target.filter(r -> ANSWERABLE.contains(r.getStatus()))
                .ifPresent(r -> r.setStatus(reply.reply() == PatientReplied.Reply.CONFIRM
                        ? ReminderStatus.CONFIRMED : ReminderStatus.RESCHEDULE_REQUESTED));
    }

    private Optional<Instant> plan(Visit visit, LocalDate dueDate) {
        return policy.resolve(dueDate, settingService.get(visit.getClinicId()),
                clinicService.get(visit.getClinicId()).zone(), clock.instant());
    }

    private List<Reminder> ofVisit(Visit visit) {
        return reminders.findByVisitIdAndClinicIdAndType(visit.getId(), visit.getClinicId(),
                ReminderType.FOLLOW_UP_VISIT);
    }

    /** The doctor's explicit follow-up date wins over the end of the course. */
    private static LocalDate dueDate(Visit visit, Prescription rx) {
        if (visit.getFollowUpDate() != null) return visit.getFollowUpDate();
        return rx == null ? null : rx.getEndDate();
    }

    private static void cancel(Reminder r, String reason) {
        r.setStatus(ReminderStatus.CANCELLED);
        r.setCancelReason(reason);
    }
}
