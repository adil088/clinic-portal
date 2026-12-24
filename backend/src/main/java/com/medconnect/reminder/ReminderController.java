package com.medconnect.reminder;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.dto.PageResponse;
import com.medconnect.reminder.ReminderDtos.ReminderChangeRequest;
import com.medconnect.reminder.ReminderDtos.ReminderResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Reminders")
@RestController
@RequestMapping("/api/v1/reminders")
@RequiredArgsConstructor
public class ReminderController {
    private final ReminderService reminderService;

    @GetMapping
    @PreAuthorize("hasAnyRole('DOCTOR','RECEPTIONIST')")
    ApiResponse<PageResponse<ReminderResponse>> list(
            @RequestParam(required = false) ReminderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean newestFirst,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.of(reminderService.list(status, from, to,
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                        Sort.by(newestFirst ? Sort.Direction.DESC : Sort.Direction.ASC, "scheduledAt", "id")))));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('DOCTOR')")
    ApiResponse<ReminderResponse> change(@PathVariable UUID id, @Valid @RequestBody ReminderChangeRequest req) {
        return ApiResponse.ok(reminderService.change(id, req));
    }
}
