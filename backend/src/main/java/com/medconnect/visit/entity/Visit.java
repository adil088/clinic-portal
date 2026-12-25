package com.medconnect.visit.entity;

import com.medconnect.common.entity.TenantAwareEntity;
import com.medconnect.common.security.EncryptedStringConverter;
import com.medconnect.doctor.Doctor;
import com.medconnect.patient.entity.Patient;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "visit")
@Getter
@Setter
public class Visit extends TenantAwareEntity {
    @ManyToOne(fetch = FetchType.LAZY)
    private Patient patient;
    @ManyToOne(fetch = FetchType.LAZY)
    private Doctor doctor;
    @Enumerated(EnumType.STRING)
    private VisitType visitType;
    private Instant visitDate;
    private String chiefComplaint;
    private String symptoms;
    @JdbcTypeCode(SqlTypes.JSON)
    private Vitals vitals;
    @Convert(converter = EncryptedStringConverter.class)
    private String clinicalNotes;
    private String advice;
    private LocalDate followUpDate;
    private BigDecimal consultationFee;
    @Enumerated(EnumType.STRING)
    private VisitStatus status;
    private UUID parentVisitId;
    /** Of the form it was written in; see CreateVisitRequest. */
    private UUID requestId;

    @OneToMany(mappedBy = "visit", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("primary desc, id")
    private List<VisitDiagnosis> diagnoses = new ArrayList<>();

    public void addDiagnosis(VisitDiagnosis diagnosis) {
        diagnosis.setVisit(this);
        diagnoses.add(diagnosis);
    }

    public String diagnosisText() {
        return diagnoses.stream().map(VisitDiagnosis::label).collect(Collectors.joining(", "));
    }
}
