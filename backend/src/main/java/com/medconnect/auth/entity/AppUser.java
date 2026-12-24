package com.medconnect.auth.entity;

import com.medconnect.common.entity.BaseEntity;
import com.medconnect.common.security.EncryptedStringConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Not a TenantAwareEntity: login has no clinic yet and super admins never have one. */
@Entity
@Table(name = "app_user")
@Getter
@Setter
public class AppUser extends BaseEntity {
    private UUID clinicId;
    private String fullName;
    private String email;
    private String phone;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Role role;
    @Enumerated(EnumType.STRING)
    private UserStatus status = UserStatus.ACTIVE;
    private Instant lastLoginAt;

    /** Null until two-step sign-in is set up; only admins have it. */
    @Convert(converter = EncryptedStringConverter.class)
    private String totpSecret;

    private long totpLastStep;
}
