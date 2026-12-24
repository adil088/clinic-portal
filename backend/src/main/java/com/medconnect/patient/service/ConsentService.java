package com.medconnect.patient.service;

import com.medconnect.common.security.CurrentUser;
import com.medconnect.notification.Channel;
import com.medconnect.patient.entity.ConsentSource;
import com.medconnect.patient.entity.PatientConsent;
import com.medconnect.patient.repository.ClinicPatientRepository;
import com.medconnect.patient.repository.PatientConsentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConsentService {
    private final PatientConsentRepository consents;
    private final ClinicPatientRepository clinicPatients;
    private final Clock clock;

    @Transactional(readOnly = true)
    public boolean isGranted(UUID patientId, UUID clinicId, Channel channel) {
        return current(patientId, clinicId, channel).map(PatientConsent::isGranted).orElse(false);
    }

    @Transactional
    public void record(UUID patientId, UUID clinicId, Channel channel, boolean granted, ConsentSource source) {
        PatientConsent consent = new PatientConsent();
        consent.setPatientId(patientId);
        consent.setClinicId(clinicId);
        consent.setChannel(channel);
        consent.setGranted(granted);
        consent.setSource(source);
        consent.setRecordedAt(clock.instant());
        consent.setRecordedBy(CurrentUser.optionalId().orElse(null));
        consents.save(consent);
    }

    /**
     * Consent tick on the registration or visit form. It never overrides a patient's own STOP, because the
     * box may simply be ticked by default; that needs an explicit POST /patients/{id}/consents.
     */
    @Transactional
    public void recordFromForm(UUID patientId, UUID clinicId, Boolean whatsappConsent) {
        if (whatsappConsent == null) return;
        var current = current(patientId, clinicId, Channel.WHATSAPP);
        if (current.isPresent() && (current.get().isGranted() == whatsappConsent
                || current.get().getSource() == ConsentSource.PATIENT_REPLY_STOP)) return;
        record(patientId, clinicId, Channel.WHATSAPP, whatsappConsent, ConsentSource.RECEPTION_FORM);
    }

    /** STOP covers everyone on this phone, at every clinic, because all clinics share the platform number. */
    @Transactional
    public void optOut(String phone) {
        clinicPatients.findAllByPhone(phone).stream()
                .filter(cp -> isGranted(cp.getPatient().getId(), cp.getClinicId(), Channel.WHATSAPP))
                .forEach(cp -> record(cp.getPatient().getId(), cp.getClinicId(), Channel.WHATSAPP, false,
                        ConsentSource.PATIENT_REPLY_STOP));
    }

    private Optional<PatientConsent> current(UUID patientId, UUID clinicId, Channel channel) {
        return consents.findFirstByPatientIdAndClinicIdAndChannelOrderByRecordedAtDesc(patientId, clinicId, channel);
    }
}
