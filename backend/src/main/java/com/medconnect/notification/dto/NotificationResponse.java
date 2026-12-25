package com.medconnect.notification.dto;

import com.medconnect.common.util.PhoneUtil;
import com.medconnect.notification.Channel;
import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.TemplateCode;
import com.medconnect.notification.entity.Notification;

import java.time.Instant;
import java.util.UUID;

/** Delivery facts only; the message text can hold health data. */
public record NotificationResponse(UUID id, Channel channel, String recipient, TemplateCode template,
                                   ReferenceType referenceType, UUID referenceId, NotificationStatus status,
                                   String errorCode, String errorMessage, int attempts, Instant createdAt,
                                   Instant sentAt, Instant deliveredAt, Instant readAt) {
    public static NotificationResponse of(Notification n) {
        return new NotificationResponse(n.getId(), n.getChannel(),
                recipient(n),
                n.getTemplateCode(), n.getReferenceType(), n.getReferenceId(), n.getStatus(), n.getErrorCode(),
                n.getErrorMessage(), n.getAttempts(), n.getCreatedAt(), n.getSentAt(), n.getDeliveredAt(),
                n.getReadAt());
    }

    /** Patients are masked, doctors' addresses are known to the clinic. Null if the patient had no address. */
    private static String recipient(Notification n) {
        if (n.getRecipient().isEmpty()) return null;
        if (n.getChannel() != Channel.EMAIL) return PhoneUtil.mask(n.getRecipient());
        return n.getPatientId() == null ? n.getRecipient() : n.getRecipient().replaceFirst("(?<=^.)[^@]*", "******");
    }
}
