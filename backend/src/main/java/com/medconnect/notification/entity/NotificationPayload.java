package com.medconnect.notification.entity;

import java.util.List;

public record NotificationPayload(List<String> params, String documentKey, String documentFileName) {}
