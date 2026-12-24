package com.medconnect.notification.service;

import java.util.UUID;

public record NotificationDispatchEvent(UUID notificationId, UUID clinicId) {}
