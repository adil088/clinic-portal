package com.medconnect.tenant.dto;

import com.medconnect.auth.dto.ValidPassword;
import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.Role;
import com.medconnect.auth.entity.UserStatus;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.entity.ClinicSetting;
import com.medconnect.tenant.entity.ClinicStatus;
import com.medconnect.tenant.entity.ClinicType;
import com.medconnect.tenant.entity.Plan;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TenantDtos {
    private TenantDtos() {}

    public record ClinicDetails(@NotBlank @Size(max = 200) String name, @NotNull ClinicType type,
                                @Size(max = 100) String registrationNo, String phone,
                                @Email @Size(max = 150) String email, @Size(max = 300) String addressLine,
                                @Size(max = 100) String city, @Size(max = 100) String state,
                                @Size(max = 10) String pincode, String timezone) {}

    public record AdminDetails(@NotBlank @Size(max = 150) String fullName,
                               @NotBlank @Email @Size(max = 150) String email,
                               String phone, @NotBlank @ValidPassword String password) {}

    public record OnboardClinicRequest(@NotNull @Valid ClinicDetails clinic, @NotNull @Valid AdminDetails admin,
                                       Plan plan) {}

    public record ClinicStatusRequest(@NotNull ClinicStatus status) {}

    public record ClinicResponse(UUID id, String name, ClinicType type, String registrationNo, String phone,
                                 String email, String addressLine, String city, String state, String pincode,
                                 String timezone, ClinicStatus status, Instant createdAt) {
        public static ClinicResponse of(Clinic c) {
            return new ClinicResponse(c.getId(), c.getName(), c.getType(), c.getRegistrationNo(), c.getPhone(),
                    c.getEmail(), c.getAddressLine(), c.getCity(), c.getState(), c.getPincode(), c.getTimezone(),
                    c.getStatus(), c.getCreatedAt());
        }
    }

    public record SettingsDto(@NotNull @Min(0) @Max(30) Integer reminderDaysBefore,
                              @NotNull @Min(0) @Max(23) Integer reminderSendHour,
                              @NotNull @Min(0) @Max(23) Integer quietHoursStart,
                              @NotNull @Min(0) @Max(23) Integer quietHoursEnd,
                              @NotNull Boolean skipPastReminders,
                              @NotNull Boolean whatsappEnabled,
                              @NotNull Boolean smsFallbackEnabled,
                              @NotNull Boolean includeDiagnosis,
                              @NotNull @Pattern(regexp = "en|hi", message = "must be en or hi") String defaultLanguage) {
        public static SettingsDto of(ClinicSetting s) {
            return new SettingsDto(s.getReminderDaysBefore(), s.getReminderSendHour(), s.getQuietHoursStart(),
                    s.getQuietHoursEnd(), s.isSkipPastReminders(), s.isWhatsappEnabled(), s.isSmsFallbackEnabled(),
                    s.isIncludeDiagnosis(), s.getDefaultLanguage());
        }
    }

    public record DoctorDetails(@NotBlank @Size(max = 50) String registrationNo,
                                @Size(max = 100) String specialization, @Size(max = 200) String qualification,
                                @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal consultationFee) {}

    /** doctor is required when role is DOCTOR. */
    public record CreateUserRequest(@NotBlank @Size(max = 150) String fullName,
                                    @NotBlank @Email @Size(max = 150) String email, String phone,
                                    @NotBlank @ValidPassword String password, @NotNull Role role,
                                    @Valid DoctorDetails doctor) {}

    public record UserStatusRequest(@NotNull UserStatus status) {}

    public record UserResponse(UUID id, String fullName, String email, String phone, Role role, UserStatus status,
                               Instant lastLoginAt) {
        public static UserResponse of(AppUser u) {
            return new UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(),
                    u.getStatus(), u.getLastLoginAt());
        }
    }
}
