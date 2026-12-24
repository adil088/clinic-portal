package com.medconnect.notification;

import java.util.UUID;

/** reminderId is known only when the patient replied to that very message; otherwise null. */
public record PatientReplied(String phone, UUID reminderId, Reply reply) {
    public enum Reply { CONFIRM, RESCHEDULE }
}
