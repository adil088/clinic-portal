package com.medconnect.notification.service;

import com.medconnect.notification.Channel;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.TemplateCode;

import java.util.List;
import java.util.UUID;

/** patientId is null for messages to doctors, which need no patient consent. */
public record NotificationRequest(UUID patientId, UUID visitId, String recipient, Channel channel,
                                  TemplateCode template, List<String> params, String documentKey,
                                  String documentFileName, ReferenceType referenceType, UUID referenceId,
                                  String idempotencyKey) {
    /** NotificationService adds the clinic's channel and the patient's address for it. {1} must be the patient's name. */
    public static NotificationRequest toPatient(UUID patientId, UUID visitId, TemplateCode template,
                                                List<String> params, String documentKey, String documentFileName,
                                                ReferenceType referenceType, UUID referenceId, String idempotencyKey) {
        return new NotificationRequest(patientId, visitId, null, null, template, params, documentKey,
                documentFileName, referenceType, referenceId, idempotencyKey);
    }
}
