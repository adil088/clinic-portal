package com.medconnect.patient.controller;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.dto.PageResponse;
import com.medconnect.patient.dto.PatientDtos.ConsentRequest;
import com.medconnect.patient.dto.PatientDtos.MedicalInfoRequest;
import com.medconnect.patient.dto.PatientDtos.PatientInput;
import com.medconnect.patient.dto.PatientDtos.PatientProfile;
import com.medconnect.patient.dto.PatientDtos.PatientSummary;
import com.medconnect.patient.dto.PatientDtos.UpdatePatientRequest;
import com.medconnect.patient.service.PatientService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Patients")
@RestController
@RequestMapping("/api/v1/patients")
@PreAuthorize("hasAnyRole('DOCTOR','RECEPTIONIST')")
@RequiredArgsConstructor
public class PatientController {
    private final PatientService patientService;

    @GetMapping("/search")
    ApiResponse<PageResponse<PatientSummary>> search(@RequestParam(required = false) String phone,
                                                     @RequestParam(required = false) String name,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100));
        return ApiResponse.ok(PageResponse.of(patientService.search(phone, name, pageable)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<PatientSummary> register(@Valid @RequestBody PatientInput req) {
        return ApiResponse.ok(patientService.register(req));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('DOCTOR')")
    ApiResponse<PatientProfile> profile(@PathVariable UUID id) {
        return ApiResponse.ok(patientService.getProfile(id));
    }

    @GetMapping("/{id}/summary")
    ApiResponse<PatientSummary> summary(@PathVariable UUID id) {
        return ApiResponse.ok(patientService.getSummary(id));
    }

    @PutMapping("/{id}")
    ApiResponse<PatientSummary> update(@PathVariable UUID id, @Valid @RequestBody UpdatePatientRequest req) {
        return ApiResponse.ok(patientService.update(id, req));
    }

    @PutMapping("/{id}/medical-info")
    @PreAuthorize("hasRole('DOCTOR')")
    ApiResponse<PatientProfile> updateMedicalInfo(@PathVariable UUID id, @Valid @RequestBody MedicalInfoRequest req) {
        return ApiResponse.ok(patientService.updateMedicalInfo(id, req));
    }

    @PostMapping("/{id}/consents")
    ApiResponse<Void> setConsent(@PathVariable UUID id, @Valid @RequestBody ConsentRequest req) {
        patientService.setConsent(id, req);
        return ApiResponse.ok();
    }
}
