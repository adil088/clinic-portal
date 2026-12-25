package com.medconnect.visit.dto;

import com.medconnect.common.validation.Checks.Printable;
import com.medconnect.patient.dto.PatientDtos.PatientInput;
import com.medconnect.prescription.dto.PrescriptionDtos.PrescriptionInput;
import com.medconnect.prescription.dto.PrescriptionDtos.PrescriptionResponse;
import com.medconnect.visit.entity.Visit;
import com.medconnect.visit.entity.VisitDiagnosis;
import com.medconnect.visit.entity.VisitStatus;
import com.medconnect.visit.entity.VisitType;
import com.medconnect.visit.entity.Vitals;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class VisitDtos {
    private VisitDtos() {}

    /** diseaseId from the master list, or freeText. */
    public record DiagnosisInput(Long diseaseId, @Size(max = 300) @Printable String freeText, boolean primary) {}

    /** The part of a visit the doctor can also change later. */
    public record VisitDetails(@NotNull VisitType visitType,
                               @Size(max = 5000) @Printable String chiefComplaint,
                               @Size(max = 5000) String symptoms,
                               @Valid Vitals vitals,
                               @Size(max = 20000) String clinicalNotes,
                               @Size(max = 5000) @Printable String advice,
                               LocalDate followUpDate,
                               @Size(max = 20) List<@Valid @NotNull DiagnosisInput> diagnoses,
                               @Valid PrescriptionInput prescription) {}

    /** requestId: any new id per form. Sent again, e.g. after a lost answer, it changes the visit already saved. */
    public record CreateVisitRequest(@NotNull @Valid PatientInput patient, UUID requestId, UUID parentVisitId,
                                     @NotNull VisitType visitType,
                                     @Size(max = 5000) @Printable String chiefComplaint,
                                     @Size(max = 5000) String symptoms,
                                     @Valid Vitals vitals,
                                     @Size(max = 20000) String clinicalNotes,
                                     @Size(max = 5000) @Printable String advice,
                                     LocalDate followUpDate,
                                     @Size(max = 20) List<@Valid @NotNull DiagnosisInput> diagnoses,
                                     @Valid PrescriptionInput prescription) {
        public VisitDetails details() {
            return new VisitDetails(visitType, chiefComplaint, symptoms, vitals, clinicalNotes, advice, followUpDate,
                    diagnoses, prescription);
        }
    }

    /** messageStatus: QUEUED, SKIPPED (off, no consent or no address) or null when there is no new prescription to send. */
    public record VisitSavedResponse(UUID visitId, UUID patientId, UUID prescriptionId, LocalDate endDate,
                                     OffsetDateTime reminderScheduledFor, String messageStatus) {}

    public record DiagnosisResponse(Long diseaseId, String icd10Code, String name, boolean primary) {
        static DiagnosisResponse of(VisitDiagnosis d) {
            var disease = d.getDisease();
            return new DiagnosisResponse(disease == null ? null : disease.getId(),
                    disease == null ? null : disease.getIcd10Code(), d.label(), d.isPrimary());
        }
    }

    public record VisitSummary(UUID id, Instant visitDate, VisitType visitType, VisitStatus status, String doctorName,
                               String chiefComplaint, List<DiagnosisResponse> diagnoses) {
        public static VisitSummary of(Visit v) {
            return new VisitSummary(v.getId(), v.getVisitDate(), v.getVisitType(), v.getStatus(),
                    v.getDoctor().getUser().getFullName(), v.getChiefComplaint(),
                    v.getDiagnoses().stream().map(DiagnosisResponse::of).toList());
        }
    }

    public record VisitResponse(UUID id, UUID patientId, String patientName, UUID doctorId, String doctorName,
                                VisitType visitType, Instant visitDate, String chiefComplaint, String symptoms,
                                Vitals vitals, String clinicalNotes, String advice, LocalDate followUpDate,
                                VisitStatus status, UUID parentVisitId, List<DiagnosisResponse> diagnoses,
                                PrescriptionResponse prescription) {
        public static VisitResponse of(Visit v, PrescriptionResponse prescription) {
            return new VisitResponse(v.getId(), v.getPatient().getId(), v.getPatient().getFullName(),
                    v.getDoctor().getId(), v.getDoctor().getUser().getFullName(), v.getVisitType(), v.getVisitDate(),
                    v.getChiefComplaint(), v.getSymptoms(), v.getVitals(), v.getClinicalNotes(), v.getAdvice(),
                    v.getFollowUpDate(), v.getStatus(), v.getParentVisitId(),
                    v.getDiagnoses().stream().map(DiagnosisResponse::of).toList(), prescription);
        }
    }

    public record DiseaseResponse(Long id, String icd10Code, String name, String category) {}
}
