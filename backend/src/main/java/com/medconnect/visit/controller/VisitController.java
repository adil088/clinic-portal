package com.medconnect.visit.controller;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.dto.PageResponse;
import com.medconnect.common.util.SearchUtil;
import com.medconnect.visit.dto.VisitDtos.CreateVisitRequest;
import com.medconnect.visit.dto.VisitDtos.DiseaseResponse;
import com.medconnect.visit.dto.VisitDtos.VisitDetails;
import com.medconnect.visit.dto.VisitDtos.VisitResponse;
import com.medconnect.visit.dto.VisitDtos.VisitSavedResponse;
import com.medconnect.visit.dto.VisitDtos.VisitSummary;
import com.medconnect.visit.service.DiseaseService;
import com.medconnect.visit.service.VisitService;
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

import java.util.List;
import java.util.UUID;

@Tag(name = "Visits")
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('DOCTOR')")
@RequiredArgsConstructor
public class VisitController {
    private final VisitService visitService;
    private final DiseaseService diseaseService;

    @PostMapping("/visits")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<VisitSavedResponse> create(@Valid @RequestBody CreateVisitRequest req) {
        return ApiResponse.ok(visitService.create(req));
    }

    @PutMapping("/visits/{id}")
    ApiResponse<VisitSavedResponse> update(@PathVariable UUID id, @Valid @RequestBody VisitDetails req) {
        return ApiResponse.ok(visitService.update(id, req));
    }

    @GetMapping("/visits/{id}")
    ApiResponse<VisitResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(visitService.get(id));
    }

    @GetMapping("/patients/{patientId}/visits")
    ApiResponse<PageResponse<VisitSummary>> history(@PathVariable UUID patientId,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.of(visitService.history(patientId,
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)))));
    }

    @GetMapping("/diseases/search")
    ApiResponse<List<DiseaseResponse>> searchDiseases(@RequestParam String q) {
        return ApiResponse.ok(diseaseService.search(SearchUtil.shorten(q)));
    }
}
