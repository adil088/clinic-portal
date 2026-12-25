package com.medconnect.prescription.controller;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.common.util.SearchUtil;
import com.medconnect.notification.dto.NotificationResponse;
import com.medconnect.prescription.dto.PrescriptionDtos.MedicineRequest;
import com.medconnect.prescription.dto.PrescriptionDtos.MedicineResponse;
import com.medconnect.prescription.dto.PrescriptionDtos.PdfLink;
import com.medconnect.prescription.service.MedicineService;
import com.medconnect.prescription.service.PrescriptionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Prescriptions")
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('DOCTOR')")
@RequiredArgsConstructor
public class PrescriptionController {
    private final PrescriptionService prescriptionService;
    private final MedicineService medicineService;

    @GetMapping("/prescriptions/{id}/pdf")
    ApiResponse<PdfLink> pdf(@PathVariable UUID id) {
        return ApiResponse.ok(prescriptionService.pdfLink(id));
    }

    @PostMapping("/prescriptions/{id}/resend")
    @PreAuthorize("hasAnyRole('DOCTOR','RECEPTIONIST')")
    ApiResponse<NotificationResponse> resend(@PathVariable UUID id) {
        return ApiResponse.ok(prescriptionService.resend(id));
    }

    @GetMapping("/medicines/search")
    ApiResponse<List<MedicineResponse>> searchMedicines(@RequestParam String q) {
        return ApiResponse.ok(medicineService.search(TenantContext.requireClinicId(), SearchUtil.shorten(q)));
    }

    @PostMapping("/medicines")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<MedicineResponse> addMedicine(@Valid @RequestBody MedicineRequest req) {
        return ApiResponse.ok(medicineService.addCustom(req));
    }
}
