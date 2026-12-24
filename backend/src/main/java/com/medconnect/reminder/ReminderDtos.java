package com.medconnect.reminder;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ReminderDtos {
    private ReminderDtos() {}

    public enum Action { RESCHEDULE, CANCEL }

    /** scheduledAt is required for RESCHEDULE. */
    public record ReminderChangeRequest(@NotNull Action action, Instant scheduledAt) {}

    public record ReminderResponse(UUID id, UUID patientId, String patientName, String patientPhone, UUID doctorId,
                                   String doctorName, UUID visitId, ReminderType type, LocalDate dueDate,
                                   Instant scheduledAt, ReminderStatus status, Instant sentAt, String cancelReason) {}
}
