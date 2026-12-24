package com.medconnect.notification.controller;

import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.dto.PageResponse;
import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.dto.NotificationResponse;
import com.medconnect.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Notifications")
@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasRole('CLINIC_ADMIN')")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService notificationService;

    @GetMapping
    ApiResponse<PageResponse<NotificationResponse>> list(@RequestParam(required = false) NotificationStatus status,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.of(notificationService.list(status,
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)))));
    }

    @PostMapping("/{id}/resend")
    ApiResponse<NotificationResponse> resend(@PathVariable UUID id) {
        return ApiResponse.ok(notificationService.resend(id));
    }
}
