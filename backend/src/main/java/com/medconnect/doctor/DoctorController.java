package com.medconnect.doctor;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.doctor.DoctorDtos.DoctorProfileRequest;
import com.medconnect.doctor.DoctorDtos.DoctorResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Tag(name = "Doctor")
@RestController
@RequestMapping("/api/v1/doctors/me")
@PreAuthorize("hasRole('DOCTOR')")
@RequiredArgsConstructor
public class DoctorController {
    private final DoctorService doctorService;

    @GetMapping
    ApiResponse<DoctorResponse> profile() {
        return ApiResponse.ok(doctorService.currentProfile());
    }

    @PutMapping
    ApiResponse<DoctorResponse> update(@Valid @RequestBody DoctorProfileRequest req) {
        return ApiResponse.ok(doctorService.updateProfile(req));
    }

    @PutMapping(path = "/signature", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ApiResponse<DoctorResponse> signature(@RequestParam MultipartFile file) throws IOException {
        return ApiResponse.ok(doctorService.uploadSignature(file.getBytes()));
    }
}
