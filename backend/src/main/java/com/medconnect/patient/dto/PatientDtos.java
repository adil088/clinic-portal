package com.medconnect.patient.dto;

import com.medconnect.notification.Channel;
import com.medconnect.patient.entity.ClinicPatient;
import com.medconnect.patient.entity.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class PatientDtos {
    private static final String BLOOD_GROUP = "(A|B|AB|O)[+-]";

    private PatientDtos() {}

    /** Either id of an existing patient of the clinic, or phone + fullName to find or register one. */
    public record PatientInput(UUID id, @Size(max = 20) String phone, @Size(max = 150) String fullName,
                               Gender gender, @PastOrPresent LocalDate dateOfBirth,
                               @Pattern(regexp = BLOOD_GROUP, message = "must be like O+ or AB-") String bloodGroup,
                               Boolean whatsappConsent) {}

    /** Only what reception may see and change; the rest is in MedicalInfoRequest. */
    public record UpdatePatientRequest(@NotBlank @Size(max = 20) String phone,
                                       @NotBlank @Size(max = 150) String fullName, Gender gender,
                                       @PastOrPresent LocalDate dateOfBirth) {}

    public record MedicalInfoRequest(@Size(max = 5000) String allergies, @Size(max = 5000) String chronicNotes,
                                     @Pattern(regexp = BLOOD_GROUP, message = "must be like O+ or AB-") String bloodGroup,
                                     @Size(max = 20) String abhaId) {}

    public record ConsentRequest(@NotNull Channel channel, @NotNull Boolean granted) {}

    /** What reception may see: no clinical data. */
    public record PatientSummary(UUID id, String mrn, String fullName, String phone, Gender gender,
                                 LocalDate dateOfBirth, Instant lastVisitAt) {
        public static PatientSummary of(ClinicPatient cp) {
            var p = cp.getPatient();
            return new PatientSummary(p.getId(), cp.getClinicMrn(), p.getFullName(), p.getPhone(), p.getGender(),
                    p.getDateOfBirth(), cp.getLastVisitAt());
        }
    }

    public record PatientProfile(UUID id, String mrn, String fullName, String phone, Gender gender,
                                 LocalDate dateOfBirth, String bloodGroup, String abhaId, String allergies,
                                 String chronicNotes, boolean whatsappConsent, Instant firstVisitAt,
                                 Instant lastVisitAt) {
        public static PatientProfile of(ClinicPatient cp, boolean whatsappConsent) {
            var p = cp.getPatient();
            return new PatientProfile(p.getId(), cp.getClinicMrn(), p.getFullName(), p.getPhone(), p.getGender(),
                    p.getDateOfBirth(), p.getBloodGroup(), p.getAbhaId(), cp.getAllergies(), cp.getChronicNotes(),
                    whatsappConsent, cp.getFirstVisitAt(), cp.getLastVisitAt());
        }
    }
}
