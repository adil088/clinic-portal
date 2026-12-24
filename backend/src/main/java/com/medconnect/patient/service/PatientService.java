package com.medconnect.patient.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.common.util.PhoneUtil;
import com.medconnect.common.util.SearchUtil;
import com.medconnect.notification.Channel;
import com.medconnect.patient.dto.PatientDtos.ConsentRequest;
import com.medconnect.patient.dto.PatientDtos.MedicalInfoRequest;
import com.medconnect.patient.dto.PatientDtos.PatientInput;
import com.medconnect.patient.dto.PatientDtos.PatientProfile;
import com.medconnect.patient.dto.PatientDtos.PatientSummary;
import com.medconnect.patient.dto.PatientDtos.UpdatePatientRequest;
import com.medconnect.patient.entity.ClinicPatient;
import com.medconnect.patient.entity.ConsentSource;
import com.medconnect.patient.entity.Patient;
import com.medconnect.patient.repository.ClinicPatientRepository;
import com.medconnect.patient.repository.PatientRepository;
import com.medconnect.tenant.service.ClinicService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PatientService {
    private final PatientRepository patients;
    private final ClinicPatientRepository clinicPatients;
    private final ConsentService consentService;
    private final ClinicService clinicService;

    @Transactional
    @Audited(action = AuditAction.CREATE, entity = "PATIENT", id = "#result.id()")
    public PatientSummary register(PatientInput input) {
        return PatientSummary.of(resolve(input));
    }

    /** Finds the patient by id or by phone + name, links them to the clinic if needed, or registers a new one. */
    @Transactional
    public ClinicPatient resolve(PatientInput input) {
        UUID clinicId = TenantContext.requireClinicId();
        ClinicPatient link = input.id() != null ? getLink(input.id()) : findOrCreate(clinicId, input);
        consentService.recordFromForm(link.getPatient().getId(), clinicId, input.whatsappConsent());
        return link;
    }

    private ClinicPatient findOrCreate(UUID clinicId, PatientInput input) {
        if (!StringUtils.hasText(input.fullName())) throw BusinessException.badRequest("Patient name is required");
        String phone = PhoneUtil.normalize(input.phone());
        String name = input.fullName().trim().replaceAll("\\s+", " ");
        patients.lockPhone(phone);

        // Same phone and name but another birth date is another person, e.g. father and son.
        Patient patient = patients.findByPhoneAndName(phone, name).stream()
                .filter(p -> p.getDateOfBirth() == null || input.dateOfBirth() == null
                        || p.getDateOfBirth().equals(input.dateOfBirth()))
                .findFirst().orElseGet(() -> {
                    Patient p = new Patient();
                    p.setPhone(phone);
                    p.setFullName(name);
                    return p;
                });
        // An existing identity may come from another clinic: fill gaps, never overwrite.
        if (patient.getGender() == null) patient.setGender(input.gender());
        if (patient.getDateOfBirth() == null) patient.setDateOfBirth(input.dateOfBirth());
        if (patient.getBloodGroup() == null) patient.setBloodGroup(input.bloodGroup());
        Patient saved = patients.saveAndFlush(patient);

        return clinicPatients.find(clinicId, saved.getId()).orElseGet(() -> {
            ClinicPatient link = new ClinicPatient();
            link.setPatient(saved);
            link.setClinicMrn(clinicService.nextMrn(clinicId));
            return clinicPatients.save(link);
        });
    }

    @Transactional(readOnly = true)
    @Audited(action = AuditAction.VIEW, entity = "PATIENT_SEARCH")
    public Page<PatientSummary> search(String phone, String name, Pageable pageable) {
        boolean hasPhone = StringUtils.hasText(phone);
        boolean hasName = StringUtils.hasText(name);
        if (!hasPhone && !hasName) throw BusinessException.badRequest("Give a phone number or a name to search");
        return clinicPatients.search(TenantContext.requireClinicId(), hasPhone ? PhoneUtil.normalize(phone) : "",
                hasName ? SearchUtil.likeContains(name) : "%", pageable).map(PatientSummary::of);
    }

    @Transactional(readOnly = true)
    @Audited(action = AuditAction.VIEW, entity = "PATIENT", id = "#patientId")
    public PatientProfile getProfile(UUID patientId) {
        return profile(getLink(patientId));
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "PATIENT", id = "#patientId")
    public PatientSummary update(UUID patientId, UpdatePatientRequest req) {
        ClinicPatient link = getLink(patientId);
        Patient p = link.getPatient();
        p.setPhone(PhoneUtil.normalize(req.phone()));
        p.setFullName(req.fullName().trim().replaceAll("\\s+", " "));
        p.setGender(req.gender());
        p.setDateOfBirth(req.dateOfBirth());
        p.setBloodGroup(req.bloodGroup());
        p.setAbhaId(req.abhaId());
        return PatientSummary.of(link);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "PATIENT_MEDICAL_INFO", id = "#patientId")
    public PatientProfile updateMedicalInfo(UUID patientId, MedicalInfoRequest req) {
        ClinicPatient link = getLink(patientId);
        link.setAllergies(req.allergies());
        link.setChronicNotes(req.chronicNotes());
        return profile(link);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "PATIENT_CONSENT", id = "#patientId")
    public void setConsent(UUID patientId, ConsentRequest req) {
        ClinicPatient link = getLink(patientId);
        consentService.record(patientId, link.getClinicId(), req.channel(), req.granted(),
                ConsentSource.RECEPTION_FORM);
    }

    @Transactional
    public void markVisited(ClinicPatient link, Instant at) {
        if (link.getFirstVisitAt() == null) link.setFirstVisitAt(at);
        link.setLastVisitAt(at);
    }

    /** 404 for patients of other clinics, exactly as for unknown ids. */
    @Transactional(readOnly = true)
    public ClinicPatient getLink(UUID patientId) {
        return clinicPatients.find(TenantContext.requireClinicId(), patientId)
                .orElseThrow(() -> BusinessException.notFound("Patient"));
    }

    private PatientProfile profile(ClinicPatient link) {
        return PatientProfile.of(link, consentService.isGranted(link.getPatient().getId(), link.getClinicId(),
                Channel.WHATSAPP));
    }
}
