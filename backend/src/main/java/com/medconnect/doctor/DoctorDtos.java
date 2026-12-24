package com.medconnect.doctor;

import com.medconnect.common.validation.Checks.Printable;
import com.medconnect.common.validation.Checks.RegistrationNumber;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public final class DoctorDtos {
    private DoctorDtos() {}

    public record DoctorProfileRequest(@NotBlank @Size(max = 50) @RegistrationNumber String registrationNo,
                                       @Size(max = 100) @Printable String specialization,
                                       @Size(max = 200) @Printable String qualification,
                                       @DecimalMin("0") @DecimalMax("100000") @Digits(integer = 6, fraction = 2) BigDecimal consultationFee) {}

    public record DoctorResponse(UUID id, String fullName, String specialization, String qualification,
                                 String registrationNo, BigDecimal consultationFee, boolean hasSignature) {
        static DoctorResponse of(Doctor d) {
            return new DoctorResponse(d.getId(), d.getUser().getFullName(), d.getSpecialization(),
                    d.getQualification(), d.getRegistrationNo(), d.getConsultationFee(), d.getSignatureKey() != null);
        }
    }
}
