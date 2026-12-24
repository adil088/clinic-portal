package com.medconnect.report;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.security.CurrentUser;
import com.medconnect.report.ReportDtos.ClinicSummary;
import com.medconnect.report.ReportDtos.MonthlySummary;
import com.medconnect.report.ReportDtos.ReportFile;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;

@Tag(name = "Reports")
@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {
    private final ReportService reportService;

    @GetMapping("/doctor/monthly")
    @PreAuthorize("hasRole('DOCTOR')")
    ApiResponse<MonthlySummary> monthly(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return ApiResponse.ok(reportService.monthly(CurrentUser.doctorId(), month));
    }

    @GetMapping("/doctor/monthly/export")
    @PreAuthorize("hasRole('DOCTOR')")
    ResponseEntity<byte[]> export(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                  @RequestParam(defaultValue = "pdf") String format) {
        ReportFile file = reportService.export(CurrentUser.doctorId(), month, format);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.content());
    }

    @PostMapping("/doctor/monthly/regenerate")
    @PreAuthorize("hasRole('DOCTOR')")
    ApiResponse<MonthlySummary> regenerate(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return ApiResponse.ok(reportService.regenerate(CurrentUser.doctorId(), month));
    }

    @GetMapping("/clinic/summary")
    @PreAuthorize("hasRole('CLINIC_ADMIN')")
    ApiResponse<ClinicSummary> clinic(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(reportService.clinic(from, to));
    }
}
