package com.medconnect.reminder;

import java.util.UUID;

public record ReminderDueEvent(UUID reminderId, UUID clinicId) {}
