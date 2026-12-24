package com.medconnect.tenant.controller;

import com.medconnect.auth.dto.AuthDtos.TwoStepResetRequest;
import com.medconnect.auth.service.TwoStepService;
import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.dto.PageResponse;
import com.medconnect.tenant.dto.TenantDtos.ClinicResponse;
import com.medconnect.tenant.dto.TenantDtos.ClinicStatusRequest;
import com.medconnect.tenant.dto.TenantDtos.OnboardClinicRequest;
import com.medconnect.tenant.service.ClinicService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Super admin")
@RestController
@RequestMapping("/api/v1/admin/clinics")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class AdminClinicController {
    private final ClinicService clinicService;
    private final TwoStepService twoStepService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<ClinicResponse> onboard(@Valid @RequestBody OnboardClinicRequest req) {
        return ApiResponse.ok(clinicService.onboard(req));
    }

    @GetMapping
    ApiResponse<PageResponse<ClinicResponse>> list(@ParameterObject Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(clinicService.list(pageable)));
    }

    @PatchMapping("/{id}/status")
    ApiResponse<ClinicResponse> setStatus(@PathVariable UUID id, @Valid @RequestBody ClinicStatusRequest req) {
        return ApiResponse.ok(clinicService.setStatus(id, req.status()));
    }

    @PostMapping("/{id}/two-step/reset")
    ApiResponse<Void> resetTwoStep(@PathVariable UUID id, @Valid @RequestBody TwoStepResetRequest req) {
        twoStepService.resetClinicAdmin(id, req.email());
        return ApiResponse.ok();
    }
}
