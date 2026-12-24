package com.medconnect.patient.entity;

import com.medconnect.notification.Channel;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_consent")
@Getter
@Setter
public class PatientConsent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID patientId;
    private UUID clinicId;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    private boolean granted;
    @Enumerated(EnumType.STRING)
    private ConsentSource source;
    private Instant recordedAt;
    private UUID recordedBy;
}
