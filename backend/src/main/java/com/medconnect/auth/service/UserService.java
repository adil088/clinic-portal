package com.medconnect.auth.service;

import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.Role;
import com.medconnect.auth.entity.UserStatus;
import com.medconnect.auth.repository.AppUserRepository;
import com.medconnect.auth.repository.RefreshTokenRepository;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.exception.ErrorCode;
import com.medconnect.common.security.CurrentUser;
import com.medconnect.common.util.PhoneUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {
    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public AppUser create(UUID clinicId, String fullName, String email, String phone, String password, Role role) {
        String normalized = normalizeEmail(email);
        if (users.existsByEmail(normalized)) throw BusinessException.conflict("This email is already registered");
        AppUser user = new AppUser();
        user.setClinicId(clinicId);
        user.setFullName(fullName.trim());
        user.setEmail(normalized);
        user.setPhone(StringUtils.hasText(phone) ? PhoneUtil.normalize(phone) : null);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        return users.save(user);
    }

    @Transactional(readOnly = true)
    public Page<AppUser> list(UUID clinicId, Pageable pageable) {
        return users.findByClinicId(clinicId, pageable);
    }

    @Transactional
    public AppUser setStatus(UUID clinicId, UUID userId, UserStatus status) {
        // two admins disabling each other at the same moment would leave the clinic without one
        boolean stillAdmin = users.lockAdmins(clinicId).stream()
                .anyMatch(a -> a.getId().equals(CurrentUser.id()) && a.getStatus() == UserStatus.ACTIVE);
        if (!stillAdmin) throw new BusinessException(ErrorCode.FORBIDDEN, "This account is disabled");
        AppUser user = users.findByIdAndClinicId(userId, clinicId)
                .orElseThrow(() -> BusinessException.notFound("User"));
        user.setStatus(status);
        if (status == UserStatus.DISABLED) refreshTokens.revokeAllOfUser(userId, Instant.now());
        return user;
    }

    @Transactional(readOnly = true)
    public boolean superAdminExists() {
        return users.existsByRole(Role.SUPER_ADMIN);
    }
}
