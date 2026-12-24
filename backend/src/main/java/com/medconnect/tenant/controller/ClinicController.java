package com.medconnect.tenant.controller;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.dto.PageResponse;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.tenant.dto.TenantDtos.ClinicDetails;
import com.medconnect.tenant.dto.TenantDtos.ClinicResponse;
import com.medconnect.tenant.dto.TenantDtos.CreateUserRequest;
import com.medconnect.tenant.dto.TenantDtos.SettingsDto;
import com.medconnect.tenant.dto.TenantDtos.UserResponse;
import com.medconnect.tenant.dto.TenantDtos.UserStatusRequest;
import com.medconnect.tenant.service.ClinicService;
import com.medconnect.tenant.service.ClinicSettingService;
import com.medconnect.tenant.service.ClinicUserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Clinic")
@RestController
@RequestMapping("/api/v1/clinic")
@PreAuthorize("hasRole('CLINIC_ADMIN')")
@RequiredArgsConstructor
public class ClinicController {
    private final ClinicService clinicService;
    private final ClinicSettingService settingService;
    private final ClinicUserService userService;

    @GetMapping
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN','DOCTOR','RECEPTIONIST')")
    ApiResponse<ClinicResponse> profile() {
        return ApiResponse.ok(ClinicResponse.of(clinicService.get(TenantContext.requireClinicId())));
    }

    @PutMapping
    ApiResponse<ClinicResponse> updateProfile(@Valid @RequestBody ClinicDetails req) {
        return ApiResponse.ok(clinicService.updateProfile(TenantContext.requireClinicId(), req));
    }

    @GetMapping("/settings")
    ApiResponse<SettingsDto> settings() {
        return ApiResponse.ok(SettingsDto.of(settingService.get(TenantContext.requireClinicId())));
    }

    @PutMapping("/settings")
    ApiResponse<SettingsDto> updateSettings(@Valid @RequestBody SettingsDto req) {
        return ApiResponse.ok(settingService.update(TenantContext.requireClinicId(), req));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserResponse> createUser(@Valid @RequestBody CreateUserRequest req) {
        return ApiResponse.ok(userService.create(req));
    }

    @GetMapping("/users")
    ApiResponse<PageResponse<UserResponse>> users(@ParameterObject Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(userService.list(pageable)));
    }

    @PatchMapping("/users/{id}/status")
    ApiResponse<UserResponse> setUserStatus(@PathVariable UUID id, @Valid @RequestBody UserStatusRequest req) {
        return ApiResponse.ok(userService.setStatus(id, req.status()));
    }
}
