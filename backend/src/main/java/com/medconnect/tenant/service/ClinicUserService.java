package com.medconnect.tenant.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.Role;
import com.medconnect.auth.entity.UserStatus;
import com.medconnect.auth.service.UserService;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.security.CurrentUser;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.doctor.DoctorService;
import com.medconnect.tenant.dto.TenantDtos.CreateUserRequest;
import com.medconnect.tenant.dto.TenantDtos.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClinicUserService {
    private final UserService userService;
    private final DoctorService doctorService;

    @Transactional
    @Audited(action = AuditAction.CREATE, entity = "USER", id = "#result.id()")
    public UserResponse create(CreateUserRequest req) {
        if (req.role() == Role.SUPER_ADMIN) throw BusinessException.badRequest("This role cannot be assigned");
        if (req.role() == Role.DOCTOR && req.doctor() == null) {
            throw BusinessException.badRequest("Doctor details are required for a doctor");
        }
        UUID clinicId = TenantContext.requireClinicId();
        AppUser user = userService.create(clinicId, req.fullName(), req.email(), req.phone(), req.password(),
                req.role());
        if (req.role() == Role.DOCTOR) {
            var d = req.doctor();
            doctorService.create(user, clinicId, d.registrationNo(), d.specialization(), d.qualification(),
                    d.consultationFee());
        }
        return UserResponse.of(user);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        return userService.list(TenantContext.requireClinicId(), pageable).map(UserResponse::of);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "USER", id = "#userId")
    public UserResponse setStatus(UUID userId, UserStatus status) {
        if (userId.equals(CurrentUser.id())) throw BusinessException.badRequest("You cannot change your own status");
        return UserResponse.of(userService.setStatus(TenantContext.requireClinicId(), userId, status));
    }
}
