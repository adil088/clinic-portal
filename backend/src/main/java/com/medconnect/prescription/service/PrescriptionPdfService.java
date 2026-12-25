package com.medconnect.prescription.service;

import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.pdf.PdfRenderer;
import com.medconnect.common.storage.StorageService;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.common.util.DateUtil;
import com.medconnect.patient.service.PatientCorrected;
import com.medconnect.prescription.entity.Prescription;
import com.medconnect.prescription.repository.PrescriptionRepository;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.tenant.service.ClinicSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.Period;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PrescriptionPdfService {
    public record Line(String medicine, String dosage, String frequency, String timing, int days, Integer quantity,
                       String instructions) {}

    private final PrescriptionRepository prescriptions;
    private final ClinicService clinicService;
    private final ClinicSettingService settingService;
    private final PdfRenderer renderer;
    private final StorageService storage;
    private final TransactionTemplate tx;

    private record Draft(Map<String, Object> model, int version) {}

    /**
     * Returns the object key, creating the PDF on first use. No transaction is open while rendering or uploading,
     * so two callers may create the same file. If the prescription changed meanwhile, the upload may have replaced
     * a newer file, so it is made again.
     */
    public String ensurePdf(UUID prescriptionId) {
        String key = "clinics/%s/prescriptions/%s.pdf".formatted(TenantContext.requireClinicId(), prescriptionId);
        for (boolean outdated = false; ; outdated = true) {
            boolean force = outdated;
            Draft draft = tx.execute(s -> {
                Prescription rx = get(prescriptionId);
                return rx.getPdfKey() != null && !force ? null : draft(rx);
            });
            if (draft == null) return key;
            storage.put(key, renderer.render("prescription", withSignature(draft.model())), "application/pdf");
            Integer stored = tx.execute(s -> prescriptions.storePdfKey(prescriptionId, draft.version(), key));
            if (stored == 1) return key;
        }
    }

    private Map<String, Object> withSignature(Map<String, Object> model) {
        String signatureKey = (String) model.get("signatureKey");
        if (signatureKey != null) {
            String type = signatureKey.substring(signatureKey.lastIndexOf('.') + 1);
            model.put("signature", "data:image/" + type + ";base64,"
                    + Base64.getEncoder().encodeToString(storage.get(signatureKey)));
        }
        return model;
    }

    /** The course is still running, so the paper may be needed again. Finished prescriptions stay as they were issued. */
    @EventListener
    @Transactional
    public void forgetPdfs(PatientCorrected event) {
        prescriptions.forgetPdfsOfActive(event.patientId(), event.clinicId());
    }

    /** Right away, because a failed message that is sent again takes the stored file. */
    @Async
    @TransactionalEventListener
    public void renewPdfs(PatientCorrected event) {
        TenantContext.run(event.clinicId(), () -> {
            List<UUID> ids = tx.execute(s -> prescriptions.findActiveIds(event.patientId(), event.clinicId()));
            ids.forEach(this::ensurePdf);
        });
    }

    private Prescription get(UUID id) {
        return prescriptions.findByIdAndClinicId(id, TenantContext.requireClinicId())
                .orElseThrow(() -> BusinessException.notFound("Prescription"));
    }

    private Draft draft(Prescription rx) {
        Map<String, Object> model = new HashMap<>();
        Clinic clinic = clinicService.get(rx.getClinicId());
        var visit = rx.getVisit();
        var patient = rx.getPatient();
        LocalDate visitDay = LocalDate.ofInstant(visit.getVisitDate(), clinic.zone());

        model.put("clinicName", clinic.getName());
        model.put("clinicAddress", clinic.fullAddress());
        model.put("clinicPhone", clinic.getPhone());
        model.put("clinicRegistration", clinic.getRegistrationNo());
        model.put("doctorName", rx.getDoctor().displayName());
        model.put("qualification", rx.getDoctor().getQualification());
        model.put("specialization", rx.getDoctor().getSpecialization());
        model.put("registrationNo", rx.getDoctor().getRegistrationNo());
        model.put("signatureKey", rx.getDoctor().getSignatureKey());
        model.put("patientName", patient.getFullName());
        model.put("patientGender", patient.getGender() == null ? null
                : patient.getGender().name().charAt(0) + patient.getGender().name().substring(1).toLowerCase());
        model.put("patientAge", patient.getDateOfBirth() == null ? null
                : age(Period.between(patient.getDateOfBirth(), visitDay)));
        model.put("date", DateUtil.display(visitDay));
        model.put("vitals", visit.getVitals());
        model.put("complaint", visit.getChiefComplaint());
        model.put("diagnosis", settingService.get(rx.getClinicId()).isIncludeDiagnosis() ? visit.diagnosisText() : null);
        model.put("advice", visit.getAdvice());
        model.put("followUp", visit.getFollowUpDate() == null ? null : DateUtil.display(visit.getFollowUpDate()));
        model.put("endDate", DateUtil.display(rx.getEndDate()));
        model.put("revised", rx.isRevised());
        List<Line> lines = rx.getItems().stream().map(i -> new Line(i.getMedicineName(), i.getDosage(),
                i.getFrequency(), i.getTiming() == null ? null : i.getTiming().label, i.getDurationDays(),
                i.getQuantity(), i.getInstructions())).toList();
        model.put("items", lines);
        return new Draft(model, rx.getVersion());
    }

    /** Doses for small children depend on age in months, so years alone are not enough. */
    private static String age(Period p) {
        if (p.getYears() >= 5) return p.getYears() + " years";
        if (p.toTotalMonths() >= 1) return p.toTotalMonths() + " months";
        return p.getDays() + " days";
    }
}
