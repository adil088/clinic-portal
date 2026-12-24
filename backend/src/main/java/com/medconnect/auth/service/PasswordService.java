package com.medconnect.auth.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.AuditLogService;
import com.medconnect.audit.Audited;
import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.UserStatus;
import com.medconnect.auth.repository.AppUserRepository;
import com.medconnect.auth.repository.RefreshTokenRepository;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.exception.ErrorCode;
import com.medconnect.common.mail.MailService;
import com.medconnect.common.security.CurrentUser;
import com.medconnect.common.security.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PasswordService {
    private static final Duration OTP_TTL = Duration.ofMinutes(10);
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int MAX_PASSWORD_ATTEMPTS = 5;
    private static final int MAX_OTP_REQUESTS = 3;

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;
    private final RateLimiter rateLimiter;
    private final MailService mail;
    private final AuditLogService auditLog;
    private final SecureRandom random = new SecureRandom();

    /** Says nothing about whether the email exists; the caller always gets the same answer. */
    @Transactional(readOnly = true)
    public void sendResetOtp(String email) {
        String normalized = UserService.normalizeEmail(email);
        if (rateLimiter.hit("otp-request:" + normalized, OTP_TTL) > MAX_OTP_REQUESTS) return;
        // the slow hashing is done for unknown emails too, or the response time would tell them apart
        // 8 digits: with 6, steady guessing across many accounts would open one within days
        String otp = "%08d".formatted(random.nextInt(100_000_000));
        redis.opsForValue().set(otpKey(normalized), passwordEncoder.encode(otp), OTP_TTL);
        users.findByEmail(normalized).filter(u -> u.getStatus() == UserStatus.ACTIVE).ifPresent(user ->
            mail.sendAsync(normalized, "Password reset code",
                    "Your password reset code is " + otp + ". It is valid for 10 minutes.\n\n"
                            + "If you did not ask for it, ignore this email."));
    }

    @Transactional
    public void resetPassword(String email, String otp, String newPassword, String ip) {
        String normalized = UserService.normalizeEmail(email);
        // counted per email, not per code, so asking for new codes does not buy more guesses
        if (rateLimiter.hit("otp-attempt:" + normalized, OTP_TTL) > MAX_OTP_ATTEMPTS) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "Too many attempts; try again later");
        }
        String hash = redis.opsForValue().get(otpKey(normalized));
        if (hash == null || !passwordEncoder.matches(otp, hash)) {
            throw BusinessException.badRequest("The code is wrong or has expired");
        }
        // delete returns true for only one of two parallel requests
        if (!Boolean.TRUE.equals(redis.delete(otpKey(normalized)))) {
            throw BusinessException.badRequest("The code is wrong or has expired");
        }
        users.findByEmail(normalized).ifPresent(user -> {
            setPassword(user, newPassword);
            auditLog.record(user.getClinicId(), user.getId(), AuditAction.UPDATE, "PASSWORD",
                    user.getId().toString(), ip);
        });
        AuthService.clearLoginFailures(rateLimiter, normalized, ip);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "PASSWORD")
    public void changePassword(String currentPassword, String newPassword) {
        // someone at an unlocked computer must not be able to guess the current password
        String attempts = "change-password:" + CurrentUser.id();
        if (rateLimiter.hit(attempts, OTP_TTL) > MAX_PASSWORD_ATTEMPTS) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "Too many attempts; try again later");
        }
        AppUser user = users.findById(CurrentUser.id()).orElseThrow(() -> BusinessException.notFound("User"));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw BusinessException.badRequest("Current password is wrong");
        }
        setPassword(user, newPassword);
    }

    private void setPassword(AppUser user, String newPassword) {
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokens.revokeAllOfUser(user.getId(), Instant.now());
    }

    private static String otpKey(String email) {
        return "otp:reset:" + email;
    }
}
