package com.medconnect.reminder;

import com.medconnect.common.entity.TenantAwareEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "reminder")
@Getter
@Setter
public class Reminder extends TenantAwareEntity {
    private UUID patientId;
    private UUID doctorId;
    private UUID prescriptionId;
    private UUID visitId;
    @Enumerated(EnumType.STRING)
    private ReminderType type;
    /** Course end or follow-up date, as named in the message. */
    private LocalDate dueDate;
    private Instant scheduledAt;
    @Enumerated(EnumType.STRING)
    private ReminderStatus status;
    private Instant sentAt;
    /** Why it was cancelled or could not be sent. */
    private String cancelReason;
}
