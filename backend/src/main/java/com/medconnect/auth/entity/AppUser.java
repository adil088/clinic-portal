package com.medconnect.auth.entity;

import com.medconnect.common.entity.BaseEntity;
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
}
