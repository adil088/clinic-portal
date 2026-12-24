package com.medconnect.auth.controller;

import com.medconnect.auth.dto.AuthDtos.ChangePasswordRequest;
import com.medconnect.auth.dto.AuthDtos.ForgotPasswordRequest;
import com.medconnect.auth.dto.AuthDtos.LoginRequest;
import com.medconnect.auth.dto.AuthDtos.LoginResponse;
import com.medconnect.auth.dto.AuthDtos.RefreshRequest;
import com.medconnect.auth.dto.AuthDtos.ResetPasswordRequest;
import com.medconnect.auth.dto.AuthDtos.TokenResponse;
import com.medconnect.auth.dto.AuthDtos.TwoStepCodeRequest;
import com.medconnect.auth.dto.AuthDtos.TwoStepRequest;
import com.medconnect.auth.dto.AuthDtos.TwoStepResponse;
import com.medconnect.auth.dto.AuthDtos.TwoStepStatus;
import com.medconnect.auth.service.AuthService;
import com.medconnect.auth.service.PasswordService;
import com.medconnect.auth.service.TwoStepService;
import com.medconnect.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final PasswordService passwordService;
    private final TwoStepService twoStepService;

    @PostMapping("/login")
    ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return ApiResponse.ok(authService.login(req.email(), req.password(), http.getRemoteAddr()));
    }

    @PostMapping("/login/verify")
    ApiResponse<TwoStepResponse> verifyTwoStep(@Valid @RequestBody TwoStepRequest req, HttpServletRequest http) {
        return ApiResponse.ok(authService.verifyTwoStep(req.challenge(), req.code(), http.getRemoteAddr()));
    }

    @GetMapping("/two-step")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLINIC_ADMIN')")
    ApiResponse<TwoStepStatus> twoStep() {
        return ApiResponse.ok(new TwoStepStatus(twoStepService.recoveryCodesLeft()));
    }

    @PostMapping("/two-step/reset")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLINIC_ADMIN')")
    ApiResponse<Void> resetTwoStep(@Valid @RequestBody TwoStepCodeRequest req, HttpServletRequest http) {
        twoStepService.resetOwn(req.code(), http.getRemoteAddr());
        return ApiResponse.ok();
    }

    @PostMapping("/refresh")
    ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        return ApiResponse.ok(authService.refresh(req.refreshToken()));
    }

    @PostMapping("/logout")
    ApiResponse<Void> logout(@Valid @RequestBody RefreshRequest req) {
        authService.logout(req.refreshToken());
        return ApiResponse.ok();
    }

    @PostMapping("/forgot-password")
    ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        passwordService.sendResetOtp(req.email());
        return ApiResponse.ok();
    }

    @PostMapping("/reset-password")
    ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest req, HttpServletRequest http) {
        passwordService.resetPassword(req.email(), req.otp(), req.newPassword(), http.getRemoteAddr());
        return ApiResponse.ok();
    }

    @PostMapping("/change-password")
    ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        passwordService.changePassword(req.currentPassword(), req.newPassword());
        return ApiResponse.ok();
    }
}
