package com.medconnect.auth.dto;

import com.medconnect.auth.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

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

    public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds, UserInfo user) {}

    public record UserInfo(UUID id, String fullName, Role role, UUID clinicId, UUID doctorId) {}
}
