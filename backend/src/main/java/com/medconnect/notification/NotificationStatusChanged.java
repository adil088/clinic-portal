package com.medconnect.notification;

import java.util.UUID;

/** Published inside the transaction that changes the notification. */
public record NotificationStatusChanged(ReferenceType referenceType, UUID referenceId, NotificationStatus status,
                                        String errorCode) {}
