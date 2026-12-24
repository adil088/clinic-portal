package com.medconnect.patient.entity;

import com.medconnect.common.entity.TenantAwareEntity;
import com.medconnect.common.security.EncryptedStringConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "clinic_patient")
@Getter
@Setter
public class ClinicPatient extends TenantAwareEntity {
    @ManyToOne(fetch = FetchType.LAZY)
    private Patient patient;
    private String clinicMrn;
    @Convert(converter = EncryptedStringConverter.class)
    private String allergies;
    @Convert(converter = EncryptedStringConverter.class)
    private String chronicNotes;
    private Instant firstVisitAt;
    private Instant lastVisitAt;
}
