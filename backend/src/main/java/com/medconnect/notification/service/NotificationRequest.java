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
                                  String idempotencyKey) {}
