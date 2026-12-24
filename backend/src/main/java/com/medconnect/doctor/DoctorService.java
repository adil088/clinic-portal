package com.medconnect.doctor;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.auth.entity.AppUser;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.security.CurrentUser;
import com.medconnect.common.storage.StorageService;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.doctor.DoctorDtos.DoctorProfileRequest;
import com.medconnect.doctor.DoctorDtos.DoctorResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DoctorService {
    private final DoctorRepository doctors;
    private final StorageService storage;

    @Transactional
    public Doctor create(AppUser user, UUID clinicId, String registrationNo, String specialization,
                         String qualification, BigDecimal consultationFee) {
        Doctor doctor = new Doctor();
        doctor.setUser(user);
        doctor.setRegistrationNo(registrationNo);
        doctor.setSpecialization(specialization);
        doctor.setQualification(qualification);
        doctor.setConsultationFee(consultationFee);
        doctor.getClinicIds().add(clinicId);
        return doctors.save(doctor);
    }

    @Transactional(readOnly = true)
    public Optional<UUID> findIdByUserId(UUID userId) {
        return doctors.findIdByUserId(userId);
    }

    @Transactional(readOnly = true)
    public Doctor getInClinic(UUID doctorId, UUID clinicId) {
        return doctors.findInClinic(doctorId, clinicId).orElseThrow(() -> BusinessException.notFound("Doctor"));
    }

    /** The signed-in doctor. */
    @Transactional(readOnly = true)
    public Doctor current() {
        return getInClinic(CurrentUser.doctorId(), TenantContext.requireClinicId());
    }

    @Transactional(readOnly = true)
    public DoctorResponse currentProfile() {
        return DoctorResponse.of(current());
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "DOCTOR", id = "#result.id()")
    public DoctorResponse updateProfile(DoctorProfileRequest req) {
        Doctor doctor = current();
        doctor.setRegistrationNo(req.registrationNo());
        doctor.setSpecialization(req.specialization());
        doctor.setQualification(req.qualification());
        doctor.setConsultationFee(req.consultationFee());
        return DoctorResponse.of(doctor);
    }

    /** Image printed on the prescription PDF. The type is read from the bytes, not from the upload's header. */
    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "DOCTOR_SIGNATURE", id = "#result.id()")
    public DoctorResponse uploadSignature(byte[] image) {
        String type = imageType(image);
        Doctor doctor = current();
        String key = "doctors/%s/signature-%s.%s".formatted(doctor.getId(), UUID.randomUUID(), type);
        storage.put(key, image, "image/" + type);
        doctor.setSignatureKey(key);
        return DoctorResponse.of(doctor);
    }

    private static String imageType(byte[] b) {
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpeg";
        throw BusinessException.badRequest("The signature must be a PNG or JPEG image");
    }
}
