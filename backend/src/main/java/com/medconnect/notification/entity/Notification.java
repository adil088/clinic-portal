package com.medconnect.notification.entity;

import com.medconnect.common.entity.TenantAwareEntity;
import com.medconnect.notification.Channel;
import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.TemplateCode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification")
@Getter
@Setter
public class Notification extends TenantAwareEntity {
    private UUID patientId;
    private UUID visitId;
    private String recipient;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    @Enumerated(EnumType.STRING)
    private TemplateCode templateCode;
    private String language;
    @JdbcTypeCode(SqlTypes.JSON)
    private NotificationPayload payload;
    @Enumerated(EnumType.STRING)
    private ReferenceType referenceType;
    private UUID referenceId;
    @Enumerated(EnumType.STRING)
    private NotificationStatus status;
    private String providerMessageId;
    private String errorCode;
    private String errorMessage;
    private int attempts;
    private Instant lastAttemptAt;
    private String idempotencyKey;
    private Instant sentAt;
    private Instant deliveredAt;
    private Instant readAt;
}
