package com.medconnect.auth.service;

import com.medconnect.auth.entity.AppUser;
import com.medconnect.common.config.AppProperties;
import com.medconnect.common.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class JwtService {
    private final JwtEncoder encoder;
    private final AppProperties props;

    public String issueAccessToken(AppUser user, UUID doctorId) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.security().accessTokenTtl()))
                .claim(CurrentUser.CLAIM_ROLE, user.getRole().name());
        if (user.getClinicId() != null) claims.claim(CurrentUser.CLAIM_CLINIC, user.getClinicId().toString());
        if (doctorId != null) claims.claim(CurrentUser.CLAIM_DOCTOR, doctorId.toString());
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
    }
}
