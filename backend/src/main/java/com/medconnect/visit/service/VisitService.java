package com.medconnect.visit.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.exception.ErrorCode;
import com.medconnect.common.messaging.OutboxService;
import com.medconnect.common.messaging.Queues;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.doctor.Doctor;
import com.medconnect.doctor.DoctorService;
import com.medconnect.notification.service.NotificationService;
import com.medconnect.patient.entity.ClinicPatient;
import com.medconnect.patient.service.PatientService;
import com.medconnect.prescription.dto.PrescriptionDtos.PrescriptionInput;
import com.medconnect.prescription.dto.PrescriptionDtos.PrescriptionResponse;
import com.medconnect.prescription.entity.Prescription;
import com.medconnect.prescription.service.PrescriptionService;
import com.medconnect.reminder.ReminderService;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.visit.dto.VisitDtos.CreateVisitRequest;
import com.medconnect.visit.dto.VisitDtos.DiagnosisInput;
import com.medconnect.visit.dto.VisitDtos.VisitDetails;
import com.medconnect.visit.dto.VisitDtos.VisitResponse;
import com.medconnect.visit.dto.VisitDtos.VisitSavedResponse;
import com.medconnect.visit.dto.VisitDtos.VisitSummary;
import com.medconnect.visit.entity.Visit;
import com.medconnect.visit.entity.VisitDiagnosis;
import com.medconnect.visit.entity.VisitStatus;
import com.medconnect.visit.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VisitService {
    private static final Duration EDIT_WINDOW = Duration.ofHours(24);

    private final VisitRepository visits;
    private final VisitReader visitReader;
    private final PatientService patientService;
    private final DoctorService doctorService;
    private final DiseaseService diseaseService;
    private final PrescriptionService prescriptionService;
    private final ReminderService reminderService;
    private final NotificationService notificationService;
    private final ClinicService clinicService;
    private final OutboxService outbox;
    private final Clock clock;

    /** One transaction for everything the doctor waits for; PDF, message and reminder follow from the outbox. */
    @Transactional
    @Audited(action = AuditAction.CREATE, entity = "VISIT", id = "#result.visitId()")
    public VisitSavedResponse create(CreateVisitRequest req) {
        Doctor doctor = doctorService.current();
        ClinicPatient link = patientService.resolve(req.patient());
        if (req.requestId() != null) {
            Visit saved = visits.findByDoctorIdAndRequestId(doctor.getId(), req.requestId()).orElse(null);
            if (saved != null) {
                if (!saved.getPatient().getId().equals(link.getPatient().getId())) {
                    throw BusinessException.badRequest("This request id belongs to another patient's visit");
                }
                return update(saved.getId(), req.details());
            }
        }
        Instant now = clock.instant();

        Visit visit = new Visit();
        visit.setRequestId(req.requestId());
        visit.setClinicId(TenantContext.requireClinicId());
        visit.setPatient(link.getPatient());
        visit.setDoctor(doctor);
        visit.setVisitDate(now);
        visit.setStatus(VisitStatus.COMPLETED);
        visit.setConsultationFee(doctor.getConsultationFee());
        if (req.parentVisitId() != null) {
            Visit parent = visitReader.get(req.parentVisitId());
            if (!parent.getPatient().getId().equals(link.getPatient().getId())) {
                throw BusinessException.badRequest("The parent visit belongs to another patient");
            }
            visit.setParentVisitId(parent.getId());
        }
        apply(visit, req.details());
        visits.saveAndFlush(visit);
        patientService.markVisited(link, now);

        Prescription prescription = hasItems(req.prescription())
                ? prescriptionService.create(visit, req.prescription(), today(), false) : null;
        reminderService.cancelBecausePatientReturned(link.getPatient().getId(), doctor.getId());
        return finish(visit, prescription, prescription != null);
    }

    /** Allowed for the visit's own doctor within 24 hours. A changed prescription replaces the old one. */
    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "VISIT", id = "#id")
    public VisitSavedResponse update(UUID id, VisitDetails req) {
        Visit visit = visitReader.lock(id);
        if (!visit.getDoctor().getId().equals(doctorService.current().getId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only the doctor who recorded the visit can edit it");
        }
        if (visit.getCreatedAt().plus(EDIT_WINDOW).isBefore(clock.instant())) {
            throw new BusinessException(ErrorCode.EDIT_WINDOW_CLOSED, "A visit can be edited only within 24 hours");
        }
        apply(visit, req);

        Prescription current = prescriptionService.findCurrent(id).orElse(null);
        boolean changed = hasItems(req.prescription())
                ? current == null || !prescriptionService.hasSameItems(current, req.prescription())
                : current != null;
        if (changed) {
            boolean revised = current != null;
            LocalDate start = revised ? current.getStartDate() : today();
            if (revised) prescriptionService.supersede(current);
            current = hasItems(req.prescription())
                    ? prescriptionService.create(visit, req.prescription(), start, revised) : null;
        }
        visits.flush();
        reminderService.cancelOutdated(visit, current);
        return finish(visit, current, changed && current != null);
    }

    @Transactional(readOnly = true)
    @Audited(action = AuditAction.VIEW, entity = "VISIT", id = "#id")
    public VisitResponse get(UUID id) {
        Visit visit = visitReader.get(id);
        return VisitResponse.of(visit, prescriptionService.findCurrent(id).map(PrescriptionResponse::of).orElse(null));
    }

    @Transactional(readOnly = true)
    @Audited(action = AuditAction.VIEW, entity = "PATIENT_VISITS", id = "#patientId")
    public Page<VisitSummary> history(UUID patientId, Pageable pageable) {
        patientService.getLink(patientId);
        return visits.findByClinicIdAndPatientIdOrderByVisitDateDesc(TenantContext.requireClinicId(), patientId,
                pageable).map(VisitSummary::of);
    }

    private VisitSavedResponse finish(Visit visit, Prescription prescription, boolean sendsPrescription) {
        outbox.record("VISIT", visit.getId(), Queues.VISIT_COMPLETED,
                new VisitCompletedEvent(visit.getId(), visit.getClinicId()));
        String messageStatus = !sendsPrescription ? null
                : notificationService.canMessage(visit.getClinicId(), visit.getPatient().getId())
                ? "QUEUED" : "SKIPPED";
        return new VisitSavedResponse(visit.getId(), visit.getPatient().getId(),
                prescription == null ? null : prescription.getId(),
                prescription == null ? null : prescription.getEndDate(),
                reminderService.preview(visit, prescription).orElse(null), messageStatus);
    }

    private void apply(Visit visit, VisitDetails d) {
        // an unchanged date may be in the past by the time the visit is edited
        if (d.followUpDate() != null && !d.followUpDate().equals(visit.getFollowUpDate())) {
            if (d.followUpDate().isBefore(today())) throw BusinessException.badRequest("Follow-up date cannot be in the past");
            if (d.followUpDate().isAfter(today().plusYears(2))) {
                throw BusinessException.badRequest("Follow-up date must be within two years");
            }
        }
        visit.setVisitType(d.visitType());
        visit.setChiefComplaint(d.chiefComplaint());
        visit.setSymptoms(d.symptoms());
        visit.setVitals(d.vitals());
        visit.setClinicalNotes(d.clinicalNotes());
        visit.setAdvice(d.advice());
        visit.setFollowUpDate(d.followUpDate());
        visit.getDiagnoses().clear();
        if (d.diagnoses() != null) d.diagnoses().forEach(input -> visit.addDiagnosis(toDiagnosis(input)));
    }

    private VisitDiagnosis toDiagnosis(DiagnosisInput input) {
        if (input.diseaseId() == null && !StringUtils.hasText(input.freeText())) {
            throw BusinessException.badRequest("A diagnosis needs a disease id or free text");
        }
        VisitDiagnosis diagnosis = new VisitDiagnosis();
        if (input.diseaseId() != null) diagnosis.setDisease(diseaseService.get(input.diseaseId()));
        diagnosis.setFreeText(StringUtils.hasText(input.freeText()) ? input.freeText().trim() : null);
        diagnosis.setPrimary(input.primary());
        return diagnosis;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(clinicService.get(TenantContext.requireClinicId()).zone()));
    }

    private static boolean hasItems(PrescriptionInput input) {
        return input != null && input.items() != null && !input.items().isEmpty();
    }
}
