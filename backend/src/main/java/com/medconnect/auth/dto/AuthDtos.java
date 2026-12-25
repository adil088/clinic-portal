package com.medconnect.auth.dto;

import com.medconnect.notification.Channel;
import com.medconnect.auth.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(@NotBlank @Email @Size(max = 150) String email, @NotBlank @Size(max = 200) String password) {}

    public record RefreshRequest(@NotBlank @Size(max = 200) String refreshToken) {}

    public record ForgotPasswordRequest(@NotBlank @Email @Size(max = 150) String email) {}

    public record ResetPasswordRequest(@NotBlank @Email @Size(max = 150) String email,
                                       @NotBlank @Pattern(regexp = "\\d{8}", message = "must be 8 digits") String otp,
                                       @NotBlank @ValidPassword String newPassword) {}

    public record ChangePasswordRequest(@NotBlank @Size(max = 200) String currentPassword,
                                        @NotBlank @ValidPassword String newPassword) {}

    public record TwoStepRequest(@NotBlank @Size(max = 100) String challenge, @NotBlank @Size(max = 40) String code) {}

    public record TwoStepCodeRequest(@NotBlank @Size(max = 40) String code) {}

    public record TwoStepResetRequest(@NotBlank @Email @Size(max = 150) String email) {}

    /** Admins get a challenge first, everyone else is signed in. */
    public sealed interface LoginResponse {}

    public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds, UserInfo user)
            implements LoginResponse {}

    /** setup is null when the authenticator app is already set up. */
    public record TwoStepChallenge(String challenge, TwoStepSetup setup) implements LoginResponse {}

    public record TwoStepSetup(String secret, String appLink) {}

    /** The recovery codes are shown once, right after the setup; otherwise the list is empty. */
    public record TwoStepResponse(TokenResponse session, List<String> recoveryCodes) {}

    public record TwoStepStatus(long recoveryCodesLeft) {}

    /** patientChannel: how the clinic sends messages to its patients; null for super admins. */
    public record UserInfo(UUID id, String fullName, Role role, UUID clinicId, UUID doctorId, Channel patientChannel) {}
}
