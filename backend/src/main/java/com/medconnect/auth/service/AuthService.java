package com.medconnect.auth.service;

import com.medconnect.tenant.service.ClinicSettingService;
import com.medconnect.audit.AuditAction;
import com.medconnect.audit.AuditLogService;
import com.medconnect.auth.dto.AuthDtos.LoginResponse;
import com.medconnect.auth.dto.AuthDtos.TokenResponse;
import com.medconnect.auth.dto.AuthDtos.TwoStepResponse;
import com.medconnect.auth.dto.AuthDtos.UserInfo;
import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.RefreshToken;
import com.medconnect.auth.entity.Role;
import com.medconnect.auth.entity.UserStatus;
import com.medconnect.auth.repository.AppUserRepository;
import com.medconnect.auth.repository.RefreshTokenRepository;
import com.medconnect.common.config.AppProperties;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.exception.ErrorCode;
import com.medconnect.common.security.RateLimiter;
import com.medconnect.doctor.DoctorService;
import com.medconnect.tenant.service.ClinicService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final Duration LOST_ANSWER_GRACE = Duration.ofSeconds(30);

    private final ClinicSettingService settingService;
    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final DoctorService doctorService;
    private final ClinicService clinicService;
    private final RateLimiter rateLimiter;
    private final AuditLogService auditLog;
    private final TwoStepService twoStep;
    private final AppProperties props;
    private final SecureRandom random = new SecureRandom();
    /** Compared when the email is unknown, so that response time does not reveal which emails exist. */
    private String dummyHash;

    @PostConstruct
    void prepareDummyHash() {
        dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    private static String perSource(String email, String ip) {
        return "login:" + email + ":" + ip;
    }

    private static String perAccount(String email) {
        return "login:" + email;
    }

    /** For someone who has just proved that the mailbox is theirs. */
    static void clearLoginFailures(RateLimiter limiter, String email, String ip) {
        limiter.reset(perSource(email, ip));
        limiter.reset(perAccount(email));
    }

    /** Each role has its own sign-in; the limits on guessing are shared, so trying another one buys no more guesses. */
    @Transactional
    public LoginResponse login(Role role, String email, String password, String ip) {
        String normalized = UserService.normalizeEmail(email);
        String perSource = perSource(normalized, ip);
        String perAccount = perAccount(normalized);
        int max = props.security().maxLoginFailures();
        Duration window = props.security().loginFailureWindow();
        // Counted before the slow password check, or many guesses sent at once would all get through.
        // The per-account limit is higher, so one stranger cannot easily lock a doctor out.
        if (rateLimiter.hit(perSource, window) > max || rateLimiter.hit(perAccount, window) > max * 10L) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "Too many failed logins; try again later");
        }

        AppUser user = users.findByEmail(normalized).orElse(null);
        boolean passwordOk = passwordEncoder.matches(password, user != null ? user.getPasswordHash() : dummyHash);
        if (user == null || !passwordOk) {
            if (user != null) {
                auditLog.record(user.getClinicId(), user.getId(), AuditAction.LOGIN_FAILED, "USER",
                        user.getId().toString(), ip);
            }
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Email or password is wrong");
        }
        rateLimiter.reset(perSource);
        rateLimiter.undo(perAccount);   // only failures count, whoever caused them
        // only after the right password, so that nobody else learns what an account is
        if (user.getRole() != role) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "This is not the sign-in for your account. Choose the one for: "
                    + user.getRole().label);
        }
        requireActive(user);

        return user.getRole().needsTwoSteps() ? twoStep.challenge(user) : startSession(user, ip);
    }

    @Transactional
    public TwoStepResponse verifyTwoStep(String challenge, String code, String ip) {
        var verified = twoStep.verify(challenge, code, ip);
        requireActive(verified.user());
        return new TwoStepResponse(startSession(verified.user(), ip), verified.newRecoveryCodes());
    }

    private TokenResponse startSession(AppUser user, String ip) {
        users.touchLastLogin(user.getId(), Instant.now());
        auditLog.record(user.getClinicId(), user.getId(), AuditAction.LOGIN, "USER", user.getId().toString(), ip);
        return issueTokens(user, UUID.randomUUID());
    }

    /**
     * Each refresh token works once. Seeing a used one again later means it was stolen, so the whole login is revoked.
     * Right away it only means that the answer got lost, e.g. by a reload or a bad connection.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse refresh(String token) {
        var invalid = new BusinessException(ErrorCode.UNAUTHORIZED, "Session expired; sign in again");
        Instant now = Instant.now();
        RefreshToken stored = refreshTokens.findByTokenHash(TokenHasher.sha256(token)).orElseThrow(() -> invalid);
        if (stored.getExpiresAt().isBefore(now)) throw invalid;
        if (refreshTokens.revoke(stored.getId(), now) == 0
                && !refreshTokens.wasJustUsed(stored.getId(), now.minus(LOST_ANSWER_GRACE))) {
            refreshTokens.revokeFamily(stored.getFamilyId(), now);
            throw invalid;
        }
        AppUser user = users.findById(stored.getUserId()).orElseThrow(() -> invalid);
        requireActive(user);
        return issueTokens(user, stored.getFamilyId());
    }

    @Transactional
    public void logout(String token) {
        refreshTokens.findByTokenHash(TokenHasher.sha256(token))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), Instant.now()));
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void deleteExpiredTokens() {
        refreshTokens.deleteExpired(Instant.now().minus(Duration.ofDays(1)));
    }

    private void requireActive(AppUser user) {
        boolean clinicActive = user.getClinicId() == null || clinicService.isActive(user.getClinicId());
        if (user.getStatus() != UserStatus.ACTIVE || !clinicActive) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "This account is disabled");
        }
    }

    private TokenResponse issueTokens(AppUser user, UUID familyId) {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        RefreshToken entity = new RefreshToken();
        entity.setUserId(user.getId());
        entity.setFamilyId(familyId);
        entity.setTokenHash(TokenHasher.sha256(refresh));
        entity.setCreatedAt(Instant.now());
        entity.setExpiresAt(Instant.now().plus(props.security().refreshTokenTtl()));
        refreshTokens.save(entity);

        UUID doctorId = doctorService.findIdByUserId(user.getId()).orElse(null);
        return new TokenResponse(jwtService.issueAccessToken(user, doctorId), refresh,
                props.security().accessTokenTtl().toSeconds(),
                new UserInfo(user.getId(), user.getFullName(), user.getRole(), user.getClinicId(), doctorId,
                        user.getClinicId() == null ? null : settingService.get(user.getClinicId()).getPatientChannel()));
    }
}
