package com.medconnect.common.security;

import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.exception.ErrorCode;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;
import java.util.UUID;

/** Typed access to the claims of the caller's access token. */
public final class CurrentUser {
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_CLINIC = "clinic";
    public static final String CLAIM_DOCTOR = "doctor";

    private CurrentUser() {}

    public static Optional<UUID> optionalId() {
        return jwt().map(j -> UUID.fromString(j.getSubject()));
    }

    public static UUID id() {
        return optionalId().orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Not signed in"));
    }

    public static Optional<UUID> optionalClinicId() {
        return claim(CLAIM_CLINIC);
    }

    public static UUID doctorId() {
        return claim(CLAIM_DOCTOR)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "Only a doctor can do this"));
    }

    private static Optional<UUID> claim(String name) {
        return jwt().map(j -> j.getClaimAsString(name)).map(UUID::fromString);
    }

    private static Optional<Jwt> jwt() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Jwt jwt ? Optional.of(jwt) : Optional.empty();
    }
}
