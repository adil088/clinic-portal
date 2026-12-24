package com.medconnect.prescription.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.storage.StorageService;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.common.util.DateUtil;
import com.medconnect.notification.Channel;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.TemplateCode;
import com.medconnect.notification.dto.NotificationResponse;
import com.medconnect.notification.service.NotificationRequest;
import com.medconnect.notification.service.NotificationService;
import com.medconnect.prescription.dto.PrescriptionDtos.ItemInput;
import com.medconnect.prescription.dto.PrescriptionDtos.PdfLink;
import com.medconnect.prescription.dto.PrescriptionDtos.PrescriptionInput;
import com.medconnect.prescription.entity.Prescription;
import com.medconnect.prescription.entity.PrescriptionItem;
import com.medconnect.prescription.entity.PrescriptionStatus;
import com.medconnect.prescription.repository.PrescriptionRepository;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.tenant.service.ClinicSettingService;
import com.medconnect.visit.entity.Visit;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PrescriptionService {
    private static final Duration LINK_TTL = Duration.ofMinutes(15);

    private final PrescriptionRepository prescriptions;
    private final MedicineService medicineService;
    private final EndDateCalculator endDateCalculator;
    private final PrescriptionPdfService pdfService;
    private final NotificationService notificationService;
    private final ClinicService clinicService;
    private final ClinicSettingService settingService;
    private final StorageService storage;
    private final TransactionTemplate tx;
    private final Clock clock;

    @Transactional
    public Prescription create(Visit visit, PrescriptionInput input, LocalDate startDate, boolean revised) {
        Prescription rx = new Prescription();
        rx.setClinicId(visit.getClinicId());
        rx.setVisit(visit);
        rx.setPatient(visit.getPatient());
        rx.setDoctor(visit.getDoctor());
        rx.setStartDate(startDate);
        rx.setEndDate(endDateCalculator.calculate(startDate,
                input.items().stream().map(ItemInput::durationDays).toList()));
        rx.setStatus(PrescriptionStatus.ACTIVE);
        rx.setRevised(revised);
        input.items().forEach(i -> rx.addItem(toItem(i)));
        return prescriptions.saveAndFlush(rx);
    }

    @Transactional
    public void supersede(Prescription rx) {
        rx.setStatus(PrescriptionStatus.SUPERSEDED);
        prescriptions.saveAndFlush(rx);   // before the replacement is inserted: one current row per visit
    }

    public boolean hasSameItems(Prescription rx, PrescriptionInput input) {
        List<ItemKey> before = rx.getItems().stream().map(ItemKey::of).toList();
        List<ItemKey> after = input.items().stream().map(this::toItem).map(ItemKey::of).toList();
        return before.equals(after);
    }

    @Transactional(readOnly = true)
    public Optional<Prescription> findCurrent(UUID visitId) {
        return prescriptions.findCurrent(visitId, TenantContext.requireClinicId());
    }

    /** Called by the queue worker: creates the PDF and sends it once. */
    public void shareCurrent(UUID visitId) {
        UUID id = tx.execute(s -> findCurrent(visitId).map(Prescription::getId).orElse(null));
        if (id != null) share(id, "PRESCRIPTION:" + id);
    }

    @Audited(action = AuditAction.EXPORT, entity = "PRESCRIPTION", id = "#id")
    public NotificationResponse resend(UUID id) {
        // same key within a minute, so a double click sends one message
        return share(id, "PRESCRIPTION:" + id + ":RESEND:" + clock.instant().getEpochSecond() / 60);
    }

    @Audited(action = AuditAction.EXPORT, entity = "PRESCRIPTION", id = "#id")
    public PdfLink pdfLink(UUID id) {
        return new PdfLink(storage.presignedUrl(pdfService.ensurePdf(id), LINK_TTL), LINK_TTL.toSeconds());
    }

    private NotificationResponse share(UUID id, String idempotencyKey) {
        String pdfKey = pdfService.ensurePdf(id);
        return tx.execute(s -> {
            Prescription rx = prescriptions.findByIdAndClinicId(id, TenantContext.requireClinicId())
                    .orElseThrow(() -> BusinessException.notFound("Prescription"));
            if (rx.getStatus() == PrescriptionStatus.SUPERSEDED || rx.getStatus() == PrescriptionStatus.CANCELLED) {
                throw BusinessException.conflict("This prescription has been replaced");
            }
            Clinic clinic = clinicService.get(rx.getClinicId());
            String diagnosis = rx.getVisit().diagnosisText();
            boolean showDiagnosis = settingService.get(rx.getClinicId()).isIncludeDiagnosis() && !diagnosis.isEmpty();
            List<String> params = List.of(rx.getPatient().getFullName(), rx.getDoctor().displayName(),
                    clinic.getName(),
                    DateUtil.display(LocalDate.ofInstant(rx.getVisit().getVisitDate(), clinic.zone())),
                    showDiagnosis ? diagnosis : "-", DateUtil.display(rx.getEndDate()));
            return notificationService.enqueue(new NotificationRequest(rx.getPatient().getId(),
                    rx.getVisit().getId(), rx.getPatient().getPhone(), Channel.WHATSAPP,
                    rx.isRevised() ? TemplateCode.PRESCRIPTION_REVISED : TemplateCode.PRESCRIPTION_SHARED, params,
                    pdfKey, "Prescription.pdf", ReferenceType.PRESCRIPTION, id, idempotencyKey));
        });
    }

    @Scheduled(cron = "0 15 * * * *")
    @SchedulerLock(name = "completePrescriptions")
    @Transactional
    public void completeFinished() {
        prescriptions.completeFinished();
    }

    private PrescriptionItem toItem(ItemInput input) {
        PrescriptionItem item = new PrescriptionItem();
        if (input.medicineId() != null) {
            item.setMedicineId(input.medicineId());
            item.setMedicineName(medicineService.get(input.medicineId()).displayName());
        } else if (StringUtils.hasText(input.medicineName())) {
            item.setMedicineName(input.medicineName().trim());
        } else {
            throw BusinessException.badRequest("Each medicine needs an id or a name");
        }
        item.setDosage(input.dosage());
        item.setFrequency(input.frequency());
        item.setTiming(input.timing());
        item.setDurationDays(input.durationDays());
        item.setQuantity(input.quantity());
        item.setInstructions(input.instructions());
        return item;
    }

    private record ItemKey(Long medicineId, String name, String dosage, String frequency, Object timing, int days,
                           Integer quantity, String instructions) {
        static ItemKey of(PrescriptionItem i) {
            return new ItemKey(i.getMedicineId(), i.getMedicineName(), i.getDosage(), i.getFrequency(), i.getTiming(),
                    i.getDurationDays(), i.getQuantity(), i.getInstructions());
        }
    }
}
