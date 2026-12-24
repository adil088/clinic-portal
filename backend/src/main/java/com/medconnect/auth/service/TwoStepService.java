package com.medconnect.auth.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.AuditLogService;
import com.medconnect.audit.Audited;
import com.medconnect.auth.dto.AuthDtos.TwoStepChallenge;
import com.medconnect.auth.dto.AuthDtos.TwoStepSetup;
import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.RecoveryCode;
import com.medconnect.auth.repository.AppUserRepository;
import com.medconnect.auth.repository.RecoveryCodeRepository;
import com.medconnect.auth.repository.RefreshTokenRepository;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.exception.ErrorCode;
import com.medconnect.common.mail.MailService;
import com.medconnect.common.security.CurrentUser;
import com.medconnect.common.security.EncryptedStringConverter;
import com.medconnect.common.security.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.binary.Base32;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Second step of an admin's sign-in. A correct password only earns a short-lived challenge; the challenge and a code
 * together earn the session. The first sign-in sets the authenticator app up.
 */
@Service
@RequiredArgsConstructor
public class TwoStepService {
    private static final String ISSUER = "Clinic Portal";
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(10);
    private static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(15);
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_ATTEMPTS_PER_DAY = 20;   // or steady guessing would succeed within months
    private static final int RECOVERY_CODES = 10;

    private final AppUserRepository users;
    private final RecoveryCodeRepository recoveryCodes;
    private final RefreshTokenRepository refreshTokens;
    private final StringRedisTemplate redis;
    private final EncryptedStringConverter encryption;
    private final RateLimiter rateLimiter;
    private final MailService mail;
    private final AuditLogService auditLog;
    private final SecureRandom random = new SecureRandom();

    record Verified(AppUser user, List<String> newRecoveryCodes) {}

    /** For someone who has just given the right password. */
    TwoStepChallenge challenge(AppUser user) {
        String challenge = randomBase32(20);
        String newSecret = user.getTotpSecret() == null ? randomBase32(20) : null;
        // the password is part of it, so that changing the password also ends a sign-in that is half done
        redis.opsForValue().set(challengeKey(challenge), String.join("\n", user.getId().toString(),
                TokenHasher.sha256(user.getPasswordHash()),
                newSecret == null ? "" : encryption.convertToDatabaseColumn(newSecret)), CHALLENGE_TTL);
        return new TwoStepChallenge(challenge,
                newSecret == null ? null : new TwoStepSetup(newSecret, appLink(user.getEmail(), newSecret)));
    }

    @Transactional
    Verified verify(String challenge, String code, String ip) {
        var expired = new BusinessException(ErrorCode.UNAUTHORIZED, "This took too long; sign in again");
        String stored = redis.opsForValue().get(challengeKey(challenge));
        if (stored == null) throw expired;
        String[] parts = stored.split("\n", -1);
        AppUser user = users.findById(UUID.fromString(parts[0])).orElseThrow(() -> expired);
        boolean settingUp = !parts[2].isEmpty();
        if (!TokenHasher.sha256(user.getPasswordHash()).equals(parts[1])
                || settingUp != (user.getTotpSecret() == null)) throw expired;

        List<String> newCodes = List.of();
        if (settingUp) {
            countAttempt(user);
            String secret = encryption.convertToEntityAttribute(parts[2]);
            long step = Totp.matchingStep(secret, normalize(code), Instant.now()).orElseThrow(() -> wrongCode(user, ip));
            user.setTotpSecret(secret);
            user.setTotpLastStep(step);
            newCodes = Stream.generate(() -> randomBase32(10)).limit(RECOVERY_CODES).toList();
            recoveryCodes.saveAll(newCodes.stream()
                    .map(c -> new RecoveryCode(user.getId(), TokenHasher.sha256(c))).toList());
            clearAttempts(user);
        } else {
            requireCode(user, code, ip);
        }
        // delete returns true for only one of two parallel requests
        if (!Boolean.TRUE.equals(redis.delete(challengeKey(challenge)))) throw expired;
        if (settingUp) {
            auditLog.record(user.getClinicId(), user.getId(), AuditAction.CREATE, "TWO_STEP", user.getId().toString(), ip);
            mail.sendAsync(user.getEmail(), "Two-step sign-in is on",
                    "An authenticator app was just set up for your Clinic Portal account.\n\n"
                            + "If this was not you, someone knows your password: tell your administrator at once.");
        }
        return new Verified(user, newCodes);
    }

    @Transactional(readOnly = true)
    public long recoveryCodesLeft() {
        return recoveryCodes.countByUserId(CurrentUser.id());
    }

    /** For a new phone or new recovery codes: the next sign-in sets everything up again. */
    @Transactional
    @Audited(action = AuditAction.DELETE, entity = "TWO_STEP")
    public void resetOwn(String code, String ip) {
        AppUser user = users.findById(CurrentUser.id()).orElseThrow(() -> BusinessException.notFound("User"));
        if (user.getTotpSecret() == null) throw BusinessException.conflict("Two-step sign-in is not set up");
        requireCode(user, code, ip);
        clear(user);
    }

    /** For a clinic admin who lost both the phone and the recovery codes. The caller must know who is asking. */
    @Transactional
    @Audited(action = AuditAction.DELETE, entity = "TWO_STEP", id = "#result")
    public UUID resetClinicAdmin(UUID clinicId, String email) {
        AppUser user = users.findByEmail(UserService.normalizeEmail(email))
                .filter(u -> clinicId.equals(u.getClinicId()) && u.getRole().needsTwoSteps())
                .orElseThrow(() -> BusinessException.notFound("Clinic admin with this email"));
        clear(user);
        clearAttempts(user);
        return user.getId();
    }

    private void clear(AppUser user) {
        user.setTotpSecret(null);
        recoveryCodes.deleteAllOfUser(user.getId());
        refreshTokens.revokeAllOfUser(user.getId(), Instant.now());
    }

    private void requireCode(AppUser user, String input, String ip) {
        countAttempt(user);
        String code = normalize(input);
        var step = Totp.matchingStep(user.getTotpSecret(), code, Instant.now());
        boolean ok = step.isPresent()
                ? users.useTotpStep(user.getId(), step.getAsLong()) == 1
                : recoveryCodes.use(user.getId(), TokenHasher.sha256(code)) == 1;
        if (!ok) throw wrongCode(user, ip);
        clearAttempts(user);
    }

    private void countAttempt(AppUser user) {
        if (rateLimiter.hit("two-step:" + user.getId(), ATTEMPT_WINDOW) > MAX_ATTEMPTS
                || rateLimiter.hit("two-step-day:" + user.getId(), Duration.ofDays(1)) > MAX_ATTEMPTS_PER_DAY) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "Too many wrong codes; try again later");
        }
    }

    private void clearAttempts(AppUser user) {
        rateLimiter.reset("two-step:" + user.getId());
        rateLimiter.reset("two-step-day:" + user.getId());
    }

    private BusinessException wrongCode(AppUser user, String ip) {
        auditLog.record(user.getClinicId(), user.getId(), AuditAction.LOGIN_FAILED, "TWO_STEP", user.getId().toString(), ip);
        return BusinessException.badRequest("The code is wrong or was already used; wait for the next one");
    }

    private String randomBase32(int bytes) {
        byte[] raw = new byte[bytes];
        random.nextBytes(raw);
        return new Base32().encodeToString(raw);
    }

    private static String normalize(String code) {
        return code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    private static String appLink(String email, String secret) {
        return UriComponentsBuilder.fromUriString("otpauth://totp/{label}").queryParam("secret", "{secret}")
                .queryParam("issuer", "{issuer}").encode()
                .buildAndExpand(ISSUER + ":" + email, secret, ISSUER).toUriString();
    }

    private static String challengeKey(String challenge) {
        return "two-step-challenge:" + TokenHasher.sha256(challenge);
    }
}
