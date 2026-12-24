package com.medconnect.patient.repository;

import com.medconnect.notification.Channel;
import com.medconnect.patient.entity.PatientConsent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PatientConsentRepository extends JpaRepository<PatientConsent, UUID> {
    Optional<PatientConsent> findFirstByPatientIdAndClinicIdAndChannelOrderByRecordedAtDesc(
            UUID patientId, UUID clinicId, Channel channel);
}
